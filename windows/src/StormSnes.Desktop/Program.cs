// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using System.Text;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.ApplicationLifetimes;
using Avalonia.Threading;
using Storm.AuroraFluid.Kit.Icons;
using Storm.AuroraFluid.Kit.Platform;
using Storm.AuroraFluid.Kit.Themes;
using StormSnes.Core.Configuration;
using StormSnes.Core.Engine;
using StormSnes.Core.Localization;
using StormSnes.Core.Native;
using StormSnes.Core.Paths;
using StormSnes.UI;
using StormSnes.UI.Windows;

namespace StormSnes.Desktop;

internal static class Program
{
    [STAThread]
    public static int Main(string[] args)
    {
        if (args.Contains("--smoke-test", StringComparer.OrdinalIgnoreCase))
        {
            return RunSmokeTest();
        }

        using var singleInstance = new AuroraSingleInstanceService("STORM_SNES");
        bool isPrimary = singleInstance.TryAcquireOrNotifyExisting(() =>
        {
            Dispatcher.UIThread.Post(() =>
            {
                if (Application.Current?.ApplicationLifetime is IClassicDesktopStyleApplicationLifetime desktop &&
                    desktop.MainWindow != null)
                {
                    var win = desktop.MainWindow;
                    if (!win.IsVisible) win.Show();
                    if (win.WindowState == WindowState.Minimized) win.WindowState = WindowState.Normal;
                    win.Activate();
                }
            });
        });

        if (!isPrimary)
        {
            return 0;
        }

        return BuildAvaloniaApp().StartWithClassicDesktopLifetime(args);
    }

    public static AppBuilder BuildAvaloniaApp()
    {
        int backendPref = 1;
        try { backendPref = GbcaSettingsStore.Load().GraphicsBackend; } catch { }
        Win32RenderingMode[] modes = backendPref == 0
            ? [
                Win32RenderingMode.AngleEgl,
                Win32RenderingMode.Wgl,
                Win32RenderingMode.Software
            ]
            : [
                Win32RenderingMode.Vulkan,
                Win32RenderingMode.AngleEgl,
                Win32RenderingMode.Wgl,
                Win32RenderingMode.Software
            ];

        var builder = AppBuilder.Configure<StormSnesApp>()
            .UsePlatformDetect()
            .With(new Win32PlatformOptions
            {
                RenderingMode = modes,
                CompositionMode =
                [
                    Win32CompositionMode.WinUIComposition,
                    Win32CompositionMode.DirectComposition,
                    Win32CompositionMode.RedirectionSurface
                ]
            });

        return AuroraGpuBootstrap.ConfigureAuroraGpu(builder);
    }

    private static int RunSmokeTest()
    {
        Console.WriteLine($"=== STORM SNES {GbcaLoc.AppVersion} SMOKE TEST ===");

        var lifetime = new ClassicDesktopStyleApplicationLifetime();
        BuildAvaloniaApp().SetupWithLifetime(lifetime);
        AuroraIconCatalog.VerifyZeroDuplicates();
        int iconCount = Enum.GetValues<AuroraIconKind>().Length;
        int themeCount = AuroraThemeManager.Instance.GetAvailableThemes().Count;
        Console.WriteLine($"[OK] Avalonia initialized | Icons={iconCount} | Themes={themeCount}");

        var mainWin = lifetime.MainWindow as StormSnesMainWindow ?? new StormSnesMainWindow();
        bool windowCreated = !string.IsNullOrWhiteSpace(mainWin.Title);
        Console.WriteLine($"[OK] MainWindow instantiated: '{mainWin.Title}'");

        bool coreAvail = NativeCoreBindings.IsAvailable;
        string coreVer = coreAvail ? NativeCoreBindings.GetVersionString() : "MISSING";
        Console.WriteLine($"[OK] Native Core: Available={coreAvail}, Version={coreVer}");
        if (!coreAvail)
        {
            Console.Error.WriteLine("[FAIL] storm_snes_core.dll failed to load.");
            return 2;
        }

        using var emu = new GbcaEmulatorSession();
        byte[] frameBuf = [];

        bool snesOk = TestSyntheticRom(emu, MakeSyntheticSnesLoRom(1, "STORMSNES USA"), "smoke_snes.sfc", ref frameBuf, out int snesW, out int snesH);
        bool sfcOk = TestSyntheticRom(emu, MakeSyntheticSnesLoRom(0, "STORMSFC JPN"), "smoke_sfc.sfc", ref frameBuf, out int sfcW, out int sfcH);

        Console.WriteLine($"[OK] Synthetic Frame Tests: SNES({snesW}x{snesH})={snesOk}, SFC({sfcW}x{sfcH})={sfcOk}");

        StormSnesPaths.EnsureDirectories();
        string reportPath = Path.Combine(StormSnesPaths.LogsDirectory, "smoke_test_report.json");
        string jsonReport = $$"""
        {
          "app": "STORM SNES",
          "version": "{{GbcaLoc.AppVersion}}",
          "avaloniaInitialized": true,
          "mainWindowTitle": "{{mainWin.Title}}",
          "nativeCoreAvailable": {{coreAvail.ToString().ToLowerInvariant()}},
          "nativeCoreVersion": "{{coreVer}}",
          "snesTest": { "passed": {{snesOk.ToString().ToLowerInvariant()}}, "width": {{snesW}}, "height": {{snesH}} },
          "sfcTest": { "passed": {{sfcOk.ToString().ToLowerInvariant()}}, "width": {{sfcW}}, "height": {{sfcH}} },
          "timestampUtc": "{{DateTime.UtcNow:O}}"
        }
        """;
        File.WriteAllText(reportPath, jsonReport, Encoding.UTF8);
        Console.WriteLine($"[OK] Smoke Report written: {reportPath}");

        bool allPassed = windowCreated && coreAvail && snesOk && sfcOk;
        mainWin.Close();
        Console.WriteLine(allPassed ? "=== ALL SMOKE TESTS PASSED (EXIT 0) ===" : "=== SMOKE TEST FAILED ===");
        return allPassed ? 0 : 1;
    }

    private static bool TestSyntheticRom(
        GbcaEmulatorSession emu,
        byte[] rom,
        string virtualName,
        ref byte[] frameBuf,
        out int actualW,
        out int actualH)
    {
        actualW = 0;
        actualH = 0;
        if (!emu.LoadRomBufferForTest(rom, virtualName, StormCoreBackend.Unified)) return false;
        for (int f = 0; f < 10; f++)
        {
            if (!emu.RunSingleFrameForTest(out actualW, out actualH)) return false;
        }
        int copied = emu.CopyCurrentFrameBgra(ref frameBuf, out actualW, out actualH);
        return copied > 0 && actualW >= 256 && actualH >= 224;
    }

    private static byte[] MakeSyntheticSnesLoRom(byte country, string title)
    {
        byte[] rom = new byte[32768];
        Array.Fill(rom, (byte)0xEA);
        // JMP $8000 at ROM 0x0000 (SNES $00:8000)
        rom[0x0000] = 0x4C;
        rom[0x0001] = 0x00;
        rom[0x0002] = 0x80;

        int hdr = 0x7FC0;
        byte[] titleBytes = Encoding.ASCII.GetBytes(title.PadRight(21)[..21]);
        Array.Copy(titleBytes, 0, rom, hdr, 21);
        rom[hdr + 0x15] = 0x20; // LoROM
        rom[hdr + 0x16] = 0x00;
        rom[hdr + 0x17] = 0x05; // 32KB
        rom[hdr + 0x18] = 0x00;
        rom[hdr + 0x19] = country;
        rom[hdr + 0x1A] = 0x01;
        rom[hdr + 0x1B] = 0x00;
        // Native & Emulation Reset Vectors -> $8000
        rom[0x7FFC] = 0x00;
        rom[0x7FFD] = 0x80;
        rom[0x7FFA] = 0x00;
        rom[0x7FFB] = 0x80;
        rom[0x7FFE] = 0x00;
        rom[0x7FFF] = 0x80;

        rom[hdr + 0x1C] = 0; rom[hdr + 0x1D] = 0; rom[hdr + 0x1E] = 0; rom[hdr + 0x1F] = 0;
        uint sum = 0;
        foreach (byte b in rom) sum += b;
        ushort csum = (ushort)(sum & 0xFFFF);
        ushort comp = (ushort)(csum ^ 0xFFFF);
        rom[hdr + 0x1C] = (byte)(comp & 0xFF);
        rom[hdr + 0x1D] = (byte)(comp >> 8);
        rom[hdr + 0x1E] = (byte)(csum & 0xFF);
        rom[hdr + 0x1F] = (byte)(csum >> 8);
        return rom;
    }
}
