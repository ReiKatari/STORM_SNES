// Copyright (c) 2026 STORM TEAM. All rights reserved.
// Licensed under the Mozilla Public License, Version 2.0 (MPL-2.0).

using Avalonia;
using Avalonia.Media.Imaging;
using Avalonia.Platform;
using SkiaSharp;
using StormSnes.Core.Configuration;
using StormSnes.Core.Localization;
using StormSnes.Core.Native;
using StormSnes.UI.Common;

namespace StormSnes.UI.Views.Emulation;

public enum HardwareShellForm
{
    SnesNa = 0,
    SfcEuro = 1,
    SnesJr = 2,
    Satellaview = 3,
    SufamiTurbo = 4,
    NssArcade = 5,
    Msu1Sym = 6,
    Aurora = 7,
}

public sealed record ConsoleSkinPalette(
    string DisplayName,
    SKColor BodyTop,
    SKColor BodyBottom,
    SKColor BezelOuter,
    SKColor BezelInner,
    SKColor AccentColor,
    SKColor SecondaryTrim,
    SKColor TextColor,
    SKColor PowerLedColor,
    HardwareShellForm Form,
    bool IsTranslucent,
    bool IsMetallic,
    string BrandTitle
)
{
    public bool IsSpClamshell => Form == HardwareShellForm.NssArcade;
    public bool IsMicro => Form == HardwareShellForm.SufamiTurbo;
    public bool IsNeon => Form == HardwareShellForm.Aurora;
}

/// <summary>
/// SkiaSharp photorealistic 3D console chassis renderer for all 6 SNES-family platforms
/// (10 unique 3D hardware shells per platform = 60 skins total).
/// </summary>
public static class GbcaConsoleSkinRenderer
{
    public static ConsoleSkinPalette GetSnesPalette(SnesConsoleSkin skin) => skin switch
    {
        SnesConsoleSkin.SnesNaPurple => new("SNES NA Classic Purple", SKColor.Parse("#C9C7D4"), SKColor.Parse("#9A97A8"), SKColor.Parse("#545263"), SKColor.Parse("#22212E"), SKColor.Parse("#7C3AED"), SKColor.Parse("#A78BFA"), SKColor.Parse("#EDE9FE"), SKColor.Parse("#EF4444"), HardwareShellForm.SnesNa, false, false, "SUPER NINTENDO"),
        SnesConsoleSkin.SnesJr => new("SNES Jr. Compact SNS-101", SKColor.Parse("#D6D5DF"), SKColor.Parse("#A6A4B3"), SKColor.Parse("#4B4A58"), SKColor.Parse("#1F1F29"), SKColor.Parse("#8B5CF6"), SKColor.Parse("#6D28D9"), SKColor.Parse("#F5F3FF"), SKColor.Parse("#EF4444"), HardwareShellForm.SnesJr, false, false, "SUPER NINTENDO JR"),
        SnesConsoleSkin.SnesSmokedCrystal => new("SNES Crystal Clear (PCB)", SKColor.Parse("#CFE0EE"), SKColor.Parse("#90ABC2"), SKColor.Parse("#526377"), SKColor.Parse("#1E2838"), SKColor.Parse("#7C3AED"), SKColor.Parse("#38BDF8"), SKColor.Parse("#F0F9FF"), SKColor.Parse("#22C55E"), HardwareShellForm.SnesNa, true, false, "SUPER NINTENDO"),
        SnesConsoleSkin.SnesAtomicAmethyst => new("SNES Smoked Obsidian", SKColor.Parse("#2D303B"), SKColor.Parse("#13151B"), SKColor.Parse("#474C5E"), SKColor.Parse("#161822"), SKColor.Parse("#A78BFA"), SKColor.Parse("#6366F1"), SKColor.Parse("#E2E8F0"), SKColor.Parse("#EF4444"), HardwareShellForm.SnesNa, true, false, "SUPER NINTENDO"),
        SnesConsoleSkin.SnesStealthCarbon => new("SNES Stealth Carbon", SKColor.Parse("#22252F"), SKColor.Parse("#0E1016"), SKColor.Parse("#3B4254"), SKColor.Parse("#101219"), SKColor.Parse("#6D28D9"), SKColor.Parse("#38BDF8"), SKColor.Parse("#E2E8F0"), SKColor.Parse("#38BDF8"), HardwareShellForm.SnesNa, false, true, "SUPER NINTENDO PRO"),
        SnesConsoleSkin.SnesGoldTriforce => new("SNES Triforce Gold Edition", SKColor.Parse("#ECC94B"), SKColor.Parse("#9B6E14"), SKColor.Parse("#451A03"), SKColor.Parse("#17130B"), SKColor.Parse("#FEF08A"), SKColor.Parse("#D97706"), SKColor.Parse("#FEF9C3"), SKColor.Parse("#22C55E"), HardwareShellForm.SnesNa, false, true, "TRIFORCE SNES"),
        SnesConsoleSkin.SnesSuperScopeNeon => new("SNES Super Scope Neon", SKColor.Parse("#272B3A"), SKColor.Parse("#12141E"), SKColor.Parse("#10B981"), SKColor.Parse("#0C1216"), SKColor.Parse("#34D399"), SKColor.Parse("#F97316"), SKColor.Parse("#ECFDF5"), SKColor.Parse("#34D399"), HardwareShellForm.Aurora, false, false, "SUPER SCOPE"),
        SnesConsoleSkin.SnesCrimsonMetroid => new("STORM Cyan Horizon", SKColor.Parse("#0E1729"), SKColor.Parse("#050914"), SKColor.Parse("#00E5FF"), SKColor.Parse("#070B16"), SKColor.Parse("#00E5FF"), SKColor.Parse("#7C3AED"), SKColor.Parse("#E0F2FE"), SKColor.Parse("#00E5FF"), HardwareShellForm.Aurora, false, false, "STORM SNES"),
        SnesConsoleSkin.SnesArcticWhite => new("STORM Emerald Matrix", SKColor.Parse("#0B1F19"), SKColor.Parse("#040D0A"), SKColor.Parse("#10B981"), SKColor.Parse("#06120E"), SKColor.Parse("#34D399"), SKColor.Parse("#059669"), SKColor.Parse("#ECFDF5"), SKColor.Parse("#34D399"), HardwareShellForm.Aurora, false, false, "STORM SNES"),
        SnesConsoleSkin.SnesStormAurora => new("STORM Crimson Forge", SKColor.Parse("#240C14"), SKColor.Parse("#0E0408"), SKColor.Parse("#F43F5E"), SKColor.Parse("#14070C"), SKColor.Parse("#FB7185"), SKColor.Parse("#F59E0B"), SKColor.Parse("#FFE4E6"), SKColor.Parse("#FB7185"), HardwareShellForm.Aurora, false, false, "STORM SNES"),
        _ => new("None", SKColors.Transparent, SKColors.Transparent, SKColor.Parse("#11131A"), SKColor.Parse("#11131A"), SKColor.Parse("#6D28D9"), SKColor.Parse("#6D28D9"), SKColors.White, SKColor.Parse("#EF4444"), HardwareShellForm.SnesNa, false, false, "SUPER NINTENDO"),
    };

    public static ConsoleSkinPalette GetSfcPalette(SfcConsoleSkin skin) => skin switch
    {
        SfcConsoleSkin.SfcConcaveRainbow => new("SFC Rainbow Concave", SKColor.Parse("#D0CED8"), SKColor.Parse("#A19FAE"), SKColor.Parse("#4B4F5E"), SKColor.Parse("#1F222C"), SKColor.Parse("#DC2626"), SKColor.Parse("#22C55E"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#EF4444"), HardwareShellForm.SfcEuro, false, false, "SUPER FAMICOM"),
        SfcConsoleSkin.SfcJrShvc => new("SFC Box Edition SHVC-001", SKColor.Parse("#C5C2CD"), SKColor.Parse("#8E8B9B"), SKColor.Parse("#3F4454"), SKColor.Parse("#1A1D26"), SKColor.Parse("#2563EB"), SKColor.Parse("#FACC15"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#EF4444"), HardwareShellForm.SfcEuro, false, false, "SHVC-001 SFC"),
        SfcConsoleSkin.SfcSmokedCrystal => new("SFC Ice Blue (PCB)", SKColor.Parse("#7DD3FC"), SKColor.Parse("#0284C7"), SKColor.Parse("#334155"), SKColor.Parse("#0F172A"), SKColor.Parse("#BAE6FD"), SKColor.Parse("#38BDF8"), SKColor.Parse("#F0F9FF"), SKColor.Parse("#38BDF8"), HardwareShellForm.SfcEuro, true, false, "SUPER FAMICOM"),
        SfcConsoleSkin.SfcStealthCarbon => new("SFC Famicom Ruby Red", SKColor.Parse("#DC2626"), SKColor.Parse("#7F1D1D"), SKColor.Parse("#FDE68A"), SKColor.Parse("#22120E"), SKColor.Parse("#FACC15"), SKColor.Parse("#FCA5A5"), SKColor.Parse("#FEF2F2"), SKColor.Parse("#FACC15"), HardwareShellForm.SfcEuro, false, true, "FAMICOM RUBY"),
        SfcConsoleSkin.SfcGoldTriforce => new("SFC Emerald Clear", SKColor.Parse("#22C55E"), SKColor.Parse("#14532D"), SKColor.Parse("#374151"), SKColor.Parse("#0F1A14"), SKColor.Parse("#86EFAC"), SKColor.Parse("#10B981"), SKColor.Parse("#ECFDF5"), SKColor.Parse("#4ADE80"), HardwareShellForm.SfcEuro, true, false, "SUPER FAMICOM"),
        SfcConsoleSkin.SfcSuperScopeNeon => new("SFC Pearl Ceramic White", SKColor.Parse("#F5F6FA"), SKColor.Parse("#CFD4DF"), SKColor.Parse("#64748B"), SKColor.Parse("#1E293B"), SKColor.Parse("#DC2626"), SKColor.Parse("#2563EB"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#EF4444"), HardwareShellForm.SfcEuro, false, true, "SUPER FAMICOM"),
        SfcConsoleSkin.SfcSakuraRose => new("SFC Charcoal Studio", SKColor.Parse("#2B2E36"), SKColor.Parse("#13151A"), SKColor.Parse("#525866"), SKColor.Parse("#0F1117"), SKColor.Parse("#FACC15"), SKColor.Parse("#22C55E"), SKColor.Parse("#F1F5F9"), SKColor.Parse("#EF4444"), HardwareShellForm.SfcEuro, false, true, "SUPER FAMICOM"),
        SfcConsoleSkin.SfcEmeraldCrono => new("SFC Cobalt Midnight", SKColor.Parse("#2563EB"), SKColor.Parse("#1E3A8A"), SKColor.Parse("#1E293B"), SKColor.Parse("#0C1222"), SKColor.Parse("#93C5FD"), SKColor.Parse("#38BDF8"), SKColor.Parse("#EFF6FF"), SKColor.Parse("#38BDF8"), HardwareShellForm.SfcEuro, false, false, "SUPER FAMICOM"),
        SfcConsoleSkin.SfcObsidianBlack => new("SFC Sakura Blossom", SKColor.Parse("#F9A8D4"), SKColor.Parse("#DB2777"), SKColor.Parse("#4A1D34"), SKColor.Parse("#1F0D18"), SKColor.Parse("#FCE7F3"), SKColor.Parse("#F472B6"), SKColor.Parse("#FDF2F8"), SKColor.Parse("#FF2442"), HardwareShellForm.SfcEuro, false, false, "SUPER FAMICOM"),
        SfcConsoleSkin.SfcStormAurora => new("STORM Aurora SFC", SKColor.Parse("#140B24"), SKColor.Parse("#06030D"), SKColor.Parse("#F43F5E"), SKColor.Parse("#0A0612"), SKColor.Parse("#FACC15"), SKColor.Parse("#22C55E"), SKColor.Parse("#FFF1F2"), SKColor.Parse("#F43F5E"), HardwareShellForm.Aurora, false, false, "STORM SFC"),
        _ => new("None", SKColors.Transparent, SKColors.Transparent, SKColor.Parse("#11131A"), SKColor.Parse("#11131A"), SKColor.Parse("#DC2626"), SKColor.Parse("#22C55E"), SKColors.White, SKColor.Parse("#EF4444"), HardwareShellForm.SfcEuro, false, false, "SUPER FAMICOM"),
    };

    public static ConsoleSkinPalette GetBsxPalette(BsxConsoleSkin skin) => skin switch
    {
        BsxConsoleSkin.BsxBaseUnit => new("Satellaview Base Unit", SKColor.Parse("#2D3242"), SKColor.Parse("#141722"), SKColor.Parse("#475569"), SKColor.Parse("#0F131D"), SKColor.Parse("#38BDF8"), SKColor.Parse("#F59E0B"), SKColor.Parse("#E0F2FE"), SKColor.Parse("#38BDF8"), HardwareShellForm.Satellaview, false, false, "BS-X SATELLAVIEW"),
        BsxConsoleSkin.BsxBroadcastSilver => new("St.GIGA Midnight Broadcast", SKColor.Parse("#111C3A"), SKColor.Parse("#070B1A"), SKColor.Parse("#1D4ED8"), SKColor.Parse("#080D1F"), SKColor.Parse("#60A5FA"), SKColor.Parse("#A78BFA"), SKColor.Parse("#DBEAFE"), SKColor.Parse("#60A5FA"), HardwareShellForm.Satellaview, false, false, "ST.GIGA BS-X"),
        BsxConsoleSkin.BsxSmokedCrystal => new("BS-X Orbital Gold", SKColor.Parse("#D4AF37"), SKColor.Parse("#7C5C0E"), SKColor.Parse("#292524"), SKColor.Parse("#12100E"), SKColor.Parse("#FEF08A"), SKColor.Parse("#F59E0B"), SKColor.Parse("#FEF9C3"), SKColor.Parse("#FACC15"), HardwareShellForm.Satellaview, false, true, "BS-X ORBIT"),
        BsxConsoleSkin.BsxStealthCarbon => new("BS-X Broadcast Cyan", SKColor.Parse("#0EA5E9"), SKColor.Parse("#0369A1"), SKColor.Parse("#1E293B"), SKColor.Parse("#091624"), SKColor.Parse("#BAE6FD"), SKColor.Parse("#22D3EE"), SKColor.Parse("#F0F9FF"), SKColor.Parse("#22D3EE"), HardwareShellForm.Satellaview, false, false, "BS-X RADIO"),
        BsxConsoleSkin.BsxGoldTriforce => new("BS-X Crystal Violet (PCB)", SKColor.Parse("#8B5CF6"), SKColor.Parse("#4C1D95"), SKColor.Parse("#312E81"), SKColor.Parse("#141126"), SKColor.Parse("#C4B5FD"), SKColor.Parse("#38BDF8"), SKColor.Parse("#EDE9FE"), SKColor.Parse("#A855F7"), HardwareShellForm.Satellaview, true, false, "BS-X SATELLAVIEW"),
        BsxConsoleSkin.BsxSuperScopeNeon => new("BS-X Carbon Titanium", SKColor.Parse("#94A3B8"), SKColor.Parse("#475569"), SKColor.Parse("#1E293B"), SKColor.Parse("#0F172A"), SKColor.Parse("#38BDF8"), SKColor.Parse("#CBD5E1"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#38BDF8"), HardwareShellForm.Satellaview, false, true, "BS-X TITANIUM"),
        BsxConsoleSkin.BsxCobaltOrbit => new("BS-X Deep Space Blue", SKColor.Parse("#1E40AF"), SKColor.Parse("#0F172A"), SKColor.Parse("#3B82F6"), SKColor.Parse("#0A1022"), SKColor.Parse("#93C5FD"), SKColor.Parse("#38BDF8"), SKColor.Parse("#EFF6FF"), SKColor.Parse("#38BDF8"), HardwareShellForm.Satellaview, true, false, "BS-X SPACE"),
        BsxConsoleSkin.BsxIndigoNight => new("BS-X Dusk Broadcast", SKColor.Parse("#EA580C"), SKColor.Parse("#7C2D12"), SKColor.Parse("#27272A"), SKColor.Parse("#18100C"), SKColor.Parse("#FED7AA"), SKColor.Parse("#F59E0B"), SKColor.Parse("#FFF7ED"), SKColor.Parse("#FB923C"), HardwareShellForm.Satellaview, false, false, "BS-X DUSK"),
        BsxConsoleSkin.BsxPearlWhite => new("BS-X Starlight Pearl", SKColor.Parse("#E2E8F0"), SKColor.Parse("#94A3B8"), SKColor.Parse("#334155"), SKColor.Parse("#141C2B"), SKColor.Parse("#38BDF8"), SKColor.Parse("#6366F1"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#38BDF8"), HardwareShellForm.Satellaview, false, true, "BS-X STAR"),
        BsxConsoleSkin.BsxStormAurora => new("STORM Nebula BS-X", SKColor.Parse("#0E1526"), SKColor.Parse("#050812"), SKColor.Parse("#38BDF8"), SKColor.Parse("#080C18"), SKColor.Parse("#38BDF8"), SKColor.Parse("#F59E0B"), SKColor.Parse("#E0F2FE"), SKColor.Parse("#38BDF8"), HardwareShellForm.Aurora, false, false, "STORM BS-X"),
        _ => new("None", SKColors.Transparent, SKColors.Transparent, SKColor.Parse("#11131A"), SKColor.Parse("#11131A"), SKColor.Parse("#38BDF8"), SKColor.Parse("#0EA5E9"), SKColors.White, SKColor.Parse("#38BDF8"), HardwareShellForm.Satellaview, false, false, "BS-X SATELLAVIEW"),
    };

    public static ConsoleSkinPalette GetSufamiPalette(SufamiConsoleSkin skin) => skin switch
    {
        SufamiConsoleSkin.SufamiTwinSlot => new("Sufami Twin-Slot Classic", SKColor.Parse("#2B3442"), SKColor.Parse("#151A22"), SKColor.Parse("#475569"), SKColor.Parse("#0D1117"), SKColor.Parse("#14B8A6"), SKColor.Parse("#EF4444"), SKColor.Parse("#F0FDFA"), SKColor.Parse("#2DD4BF"), HardwareShellForm.SufamiTurbo, false, false, "SUFAMI TURBO"),
        SufamiConsoleSkin.SufamiBandaiCyan => new("Bandai Red Edition", SKColor.Parse("#DC2626"), SKColor.Parse("#7F1D1D"), SKColor.Parse("#1F2937"), SKColor.Parse("#130C0C"), SKColor.Parse("#FACC15"), SKColor.Parse("#F87171"), SKColor.Parse("#FEF2F2"), SKColor.Parse("#FACC15"), HardwareShellForm.SufamiTurbo, false, false, "BANDAI SUFAMI"),
        SufamiConsoleSkin.SufamiSmokedCrystal => new("Sufami Cyber Teal", SKColor.Parse("#0D9488"), SKColor.Parse("#115E59"), SKColor.Parse("#1E293B"), SKColor.Parse("#081615"), SKColor.Parse("#5EEAD4"), SKColor.Parse("#2DD4BF"), SKColor.Parse("#CCFBF1"), SKColor.Parse("#2DD4BF"), HardwareShellForm.SufamiTurbo, false, false, "SUFAMI TURBO"),
        SufamiConsoleSkin.SufamiStealthCarbon => new("Sufami Smoked Amber (PCB)", SKColor.Parse("#B45309"), SKColor.Parse("#451A03"), SKColor.Parse("#334155"), SKColor.Parse("#1A120A"), SKColor.Parse("#FCD34D"), SKColor.Parse("#F59E0B"), SKColor.Parse("#FFFBEB"), SKColor.Parse("#FBBF24"), HardwareShellForm.SufamiTurbo, true, false, "SUFAMI TURBO"),
        SufamiConsoleSkin.SufamiGoldTriforce => new("Sufami Turbo Yellow", SKColor.Parse("#EAB308"), SKColor.Parse("#A16207"), SKColor.Parse("#27272A"), SKColor.Parse("#16140A"), SKColor.Parse("#FEF08A"), SKColor.Parse("#EF4444"), SKColor.Parse("#FEFCE8"), SKColor.Parse("#FACC15"), HardwareShellForm.SufamiTurbo, false, false, "SUFAMI TURBO"),
        SufamiConsoleSkin.SufamiSuperScopeNeon => new("SD Gundam RX White", SKColor.Parse("#EEF2F7"), SKColor.Parse("#BDC7D6"), SKColor.Parse("#2563EB"), SKColor.Parse("#141926"), SKColor.Parse("#EF4444"), SKColor.Parse("#FACC15"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#38BDF8"), HardwareShellForm.SufamiTurbo, false, true, "SD GUNDAM TWIN"),
        SufamiConsoleSkin.SufamiUltramanRed => new("Sufami Crystal Teal (PCB)", SKColor.Parse("#2DD4BF"), SKColor.Parse("#0F766E"), SKColor.Parse("#334155"), SKColor.Parse("#0C1918"), SKColor.Parse("#99F6E4"), SKColor.Parse("#14B8A6"), SKColor.Parse("#F0FDFA"), SKColor.Parse("#2DD4BF"), HardwareShellForm.SufamiTurbo, true, false, "SUFAMI TURBO"),
        SufamiConsoleSkin.SufamiGundamRx => new("Sufami Night Ops Matte", SKColor.Parse("#1F232E"), SKColor.Parse("#0C0E14"), SKColor.Parse("#14B8A6"), SKColor.Parse("#090C11"), SKColor.Parse("#2DD4BF"), SKColor.Parse("#6366F1"), SKColor.Parse("#E2E8F0"), SKColor.Parse("#14B8A6"), HardwareShellForm.SufamiTurbo, false, true, "SUFAMI OPS"),
        SufamiConsoleSkin.SufamiClearGlacier => new("Ultraman Metallic Silver", SKColor.Parse("#CBD5E1"), SKColor.Parse("#7E8A9C"), SKColor.Parse("#DC2626"), SKColor.Parse("#1A1C24"), SKColor.Parse("#EF4444"), SKColor.Parse("#38BDF8"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#38BDF8"), HardwareShellForm.SufamiTurbo, false, true, "ULTRA SUFAMI"),
        SufamiConsoleSkin.SufamiStormAurora => new("STORM Pulse Sufami", SKColor.Parse("#0B1F1E"), SKColor.Parse("#040D0D"), SKColor.Parse("#14B8A6"), SKColor.Parse("#061313"), SKColor.Parse("#2DD4BF"), SKColor.Parse("#00E5FF"), SKColor.Parse("#CCFBF1"), SKColor.Parse("#2DD4BF"), HardwareShellForm.Aurora, false, false, "STORM SUFAMI"),
        _ => new("None", SKColors.Transparent, SKColors.Transparent, SKColor.Parse("#11131A"), SKColor.Parse("#11131A"), SKColor.Parse("#14B8A6"), SKColor.Parse("#2DD4BF"), SKColors.White, SKColor.Parse("#2DD4BF"), HardwareShellForm.SufamiTurbo, false, false, "SUFAMI TURBO"),
    };

    public static ConsoleSkinPalette GetNssPalette(NssConsoleSkin skin) => skin switch
    {
        NssConsoleSkin.NssArcadeCabinet => new("NSS Arcade Cabinet", SKColor.Parse("#27272A"), SKColor.Parse("#0F1014"), SKColor.Parse("#F59E0B"), SKColor.Parse("#14120C"), SKColor.Parse("#FACC15"), SKColor.Parse("#EF4444"), SKColor.Parse("#FEF3C7"), SKColor.Parse("#F59E0B"), HardwareShellForm.NssArcade, false, false, "NINTENDO SUPER SYSTEM"),
        NssConsoleSkin.NssRedTent => new("NSS Crimson Marquee", SKColor.Parse("#B91C1C"), SKColor.Parse("#5C0A0A"), SKColor.Parse("#FACC15"), SKColor.Parse("#1A0B0B"), SKColor.Parse("#FDE047"), SKColor.Parse("#EF4444"), SKColor.Parse("#FEF2F2"), SKColor.Parse("#FACC15"), HardwareShellForm.NssArcade, false, false, "NSS ARCADE"),
        NssConsoleSkin.NssSmokedCrystal => new("NSS Blue Steel", SKColor.Parse("#1E3A8A"), SKColor.Parse("#0F172A"), SKColor.Parse("#60A5FA"), SKColor.Parse("#0B1120"), SKColor.Parse("#93C5FD"), SKColor.Parse("#F59E0B"), SKColor.Parse("#EFF6FF"), SKColor.Parse("#38BDF8"), HardwareShellForm.NssArcade, false, true, "NSS ARCADE"),
        NssConsoleSkin.NssStealthCarbon => new("NSS Neon Coin-Op", SKColor.Parse("#180C24"), SKColor.Parse("#08030F"), SKColor.Parse("#EC4899"), SKColor.Parse("#0E0616"), SKColor.Parse("#22D3EE"), SKColor.Parse("#FACC15"), SKColor.Parse("#FCE7F3"), SKColor.Parse("#22D3EE"), HardwareShellForm.Aurora, false, false, "COIN-OP NSS"),
        NssConsoleSkin.NssGoldTriforce => new("NSS Amber CRT Cab", SKColor.Parse("#78350F"), SKColor.Parse("#2B1205"), SKColor.Parse("#F59E0B"), SKColor.Parse("#160E07"), SKColor.Parse("#FDE047"), SKColor.Parse("#D97706"), SKColor.Parse("#FEF3C7"), SKColor.Parse("#FBBF24"), HardwareShellForm.NssArcade, false, false, "NSS CRT"),
        NssConsoleSkin.NssSuperScopeNeon => new("NSS Smoked Plexi (PCB)", SKColor.Parse("#334155"), SKColor.Parse("#0F172A"), SKColor.Parse("#F59E0B"), SKColor.Parse("#111722"), SKColor.Parse("#FBBF24"), SKColor.Parse("#38BDF8"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#F59E0B"), HardwareShellForm.NssArcade, true, false, "NSS PLEXI"),
        NssConsoleSkin.NssCrtSlate => new("NSS Vegas Gold", SKColor.Parse("#CA8A04"), SKColor.Parse("#713F12"), SKColor.Parse("#FEF08A"), SKColor.Parse("#181308"), SKColor.Parse("#FEF08A"), SKColor.Parse("#EF4444"), SKColor.Parse("#FEF9C3"), SKColor.Parse("#FACC15"), HardwareShellForm.NssArcade, false, true, "NSS GOLD"),
        NssConsoleSkin.NssCobaltCoin => new("NSS Graphite Matte", SKColor.Parse("#374151"), SKColor.Parse("#111827"), SKColor.Parse("#9CA3AF"), SKColor.Parse("#0D1117"), SKColor.Parse("#F59E0B"), SKColor.Parse("#60A5FA"), SKColor.Parse("#F3F4F6"), SKColor.Parse("#22C55E"), HardwareShellForm.NssArcade, false, true, "NSS PRO"),
        NssConsoleSkin.NssAmberMarquee => new("NSS Candy White", SKColor.Parse("#F1F5F9"), SKColor.Parse("#CBD5E1"), SKColor.Parse("#EF4444"), SKColor.Parse("#1E293B"), SKColor.Parse("#EF4444"), SKColor.Parse("#3B82F6"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#EF4444"), HardwareShellForm.NssArcade, false, false, "NSS CANDY"),
        NssConsoleSkin.NssStormAurora => new("STORM Arcade NSS", SKColor.Parse("#1A1308"), SKColor.Parse("#090602"), SKColor.Parse("#F59E0B"), SKColor.Parse("#120C04"), SKColor.Parse("#FBBF24"), SKColor.Parse("#EF4444"), SKColor.Parse("#FEF3C7"), SKColor.Parse("#FBBF24"), HardwareShellForm.Aurora, false, false, "STORM NSS"),
        _ => new("None", SKColors.Transparent, SKColors.Transparent, SKColor.Parse("#11131A"), SKColor.Parse("#11131A"), SKColor.Parse("#F59E0B"), SKColor.Parse("#EF4444"), SKColors.White, SKColor.Parse("#F59E0B"), HardwareShellForm.NssArcade, false, false, "NINTENDO SUPER SYSTEM"),
    };

    public static ConsoleSkinPalette GetMsu1Palette(Msu1ConsoleSkin skin) => skin switch
    {
        Msu1ConsoleSkin.Msu1SymphonyBlack => new("MSU-1 Symphony Black", SKColor.Parse("#1B1429"), SKColor.Parse("#090612"), SKColor.Parse("#EC4899"), SKColor.Parse("#100A1C"), SKColor.Parse("#F472B6"), SKColor.Parse("#22D3EE"), SKColor.Parse("#FDF2F8"), SKColor.Parse("#EC4899"), HardwareShellForm.Msu1Sym, false, true, "MSU-1 SYMPHONY"),
        Msu1ConsoleSkin.Msu1CdSilver => new("MSU-1 CD-Audio Gold", SKColor.Parse("#B45309"), SKColor.Parse("#451A03"), SKColor.Parse("#FDE047"), SKColor.Parse("#171005"), SKColor.Parse("#FEF08A"), SKColor.Parse("#EC4899"), SKColor.Parse("#FFFBEB"), SKColor.Parse("#FACC15"), HardwareShellForm.Msu1Sym, false, true, "MSU-1 MASTER"),
        Msu1ConsoleSkin.Msu1SmokedCrystal => new("MSU-1 Crystal Sapphire (PCB)", SKColor.Parse("#3B82F6"), SKColor.Parse("#1E3A8A"), SKColor.Parse("#93C5FD"), SKColor.Parse("#0D152B"), SKColor.Parse("#22D3EE"), SKColor.Parse("#EC4899"), SKColor.Parse("#EFF6FF"), SKColor.Parse("#22D3EE"), HardwareShellForm.Msu1Sym, true, false, "MSU-1 CRYSTAL"),
        Msu1ConsoleSkin.Msu1StealthCarbon => new("MSU-1 Studio Brushed", SKColor.Parse("#E2E8F0"), SKColor.Parse("#94A3B8"), SKColor.Parse("#64748B"), SKColor.Parse("#161B26"), SKColor.Parse("#EC4899"), SKColor.Parse("#6366F1"), SKColor.Parse("#F8FAFC"), SKColor.Parse("#EC4899"), HardwareShellForm.Msu1Sym, false, true, "MSU-1 STUDIO"),
        Msu1ConsoleSkin.Msu1GoldTriforce => new("MSU-1 Hi-Fi Magenta", SKColor.Parse("#DB2777"), SKColor.Parse("#831843"), SKColor.Parse("#F9A8D4"), SKColor.Parse("#1E0B15"), SKColor.Parse("#F472B6"), SKColor.Parse("#FACC15"), SKColor.Parse("#FDF2F8"), SKColor.Parse("#F472B6"), HardwareShellForm.Msu1Sym, false, false, "MSU-1 HI-FI"),
        Msu1ConsoleSkin.Msu1SuperScopeNeon => new("MSU-1 Carbon Fiber", SKColor.Parse("#1E293B"), SKColor.Parse("#090D16"), SKColor.Parse("#22D3EE"), SKColor.Parse("#0B101B"), SKColor.Parse("#38BDF8"), SKColor.Parse("#EC4899"), SKColor.Parse("#F0F9FF"), SKColor.Parse("#22D3EE"), HardwareShellForm.Msu1Sym, false, true, "MSU-1 CARBON"),
        Msu1ConsoleSkin.Msu1PurpleHiFi => new("MSU-1 Emerald Studio", SKColor.Parse("#047857"), SKColor.Parse("#064E3B"), SKColor.Parse("#34D399"), SKColor.Parse("#051C16"), SKColor.Parse("#6EE7B7"), SKColor.Parse("#22D3EE"), SKColor.Parse("#ECFDF5"), SKColor.Parse("#34D399"), HardwareShellForm.Msu1Sym, true, false, "MSU-1 STUDIO"),
        Msu1ConsoleSkin.Msu1TitaniumDac => new("MSU-1 Pearl Edition", SKColor.Parse("#F8FAFC"), SKColor.Parse("#CBD5E1"), SKColor.Parse("#EC4899"), SKColor.Parse("#1E1B2E"), SKColor.Parse("#F472B6"), SKColor.Parse("#38BDF8"), SKColor.Parse("#FDF2F8"), SKColor.Parse("#EC4899"), HardwareShellForm.Msu1Sym, false, true, "MSU-1 PEARL"),
        Msu1ConsoleSkin.Msu1CrimsonVinyl => new("MSU-1 Titanium", SKColor.Parse("#475569"), SKColor.Parse("#1E293B"), SKColor.Parse("#94A3B8"), SKColor.Parse("#0F172A"), SKColor.Parse("#22D3EE"), SKColor.Parse("#A855F7"), SKColor.Parse("#F1F5F9"), SKColor.Parse("#22D3EE"), HardwareShellForm.Msu1Sym, false, true, "MSU-1 TITANIUM"),
        Msu1ConsoleSkin.Msu1StormAurora => new("STORM Master MSU-1", SKColor.Parse("#1A0A22"), SKColor.Parse("#08030E"), SKColor.Parse("#EC4899"), SKColor.Parse("#0E0516"), SKColor.Parse("#EC4899"), SKColor.Parse("#22D3EE"), SKColor.Parse("#FCE7F3"), SKColor.Parse("#EC4899"), HardwareShellForm.Aurora, false, false, "STORM MSU-1"),
        _ => new("None", SKColors.Transparent, SKColors.Transparent, SKColor.Parse("#11131A"), SKColor.Parse("#11131A"), SKColor.Parse("#EC4899"), SKColor.Parse("#22D3EE"), SKColors.White, SKColor.Parse("#EC4899"), HardwareShellForm.Msu1Sym, false, false, "MSU-1 ENHANCED"),
    };

    public static bool IsSkinNone(StormPlatform platform, GbcaAppSettings settings)
    {
        if (!settings.ConsoleSkinEnabled) return true;
        return platform switch
        {
            StormPlatform.Sfc => settings.SfcConsoleSkin == SfcConsoleSkin.None,
            StormPlatform.Satellaview => settings.BsxConsoleSkin == BsxConsoleSkin.None,
            StormPlatform.SufamiTurbo => settings.SufamiConsoleSkin == SufamiConsoleSkin.None,
            StormPlatform.Nss => settings.NssConsoleSkin == NssConsoleSkin.None,
            StormPlatform.Msu1 => settings.Msu1ConsoleSkin == Msu1ConsoleSkin.None,
            _ => settings.SnesConsoleSkin == SnesConsoleSkin.None,
        };
    }

    public static bool ShouldHideSkinForScreen(StormPlatform platform, GbcaAppSettings settings)
    {
        if (IsSkinNone(platform, settings)) return true;
        var sr = settings.GetOverlayProfileForPlatform(platform).ScreenRect;
        if (sr == null) return false;
        if (sr.ScreenPreset == 2) return true;
        if (!sr.HideSkinInFullscreen) return false;
        if (StormSnesUiState.Instance.IsFullscreen) return true;
        if (sr.UseCustom && (sr.WidthFraction >= 0.94f || sr.HeightFraction >= 0.92f)) return true;
        return false;
    }

    public static ConsoleSkinPalette ResolvePalette(StormPlatform platform, GbcaAppSettings settings)
    {
        if (!settings.ConsoleSkinEnabled) return GetSnesPalette(SnesConsoleSkin.None);
        return platform switch
        {
            StormPlatform.Sfc => GetSfcPalette(settings.SfcConsoleSkin),
            StormPlatform.Satellaview => GetBsxPalette(settings.BsxConsoleSkin),
            StormPlatform.SufamiTurbo => GetSufamiPalette(settings.SufamiConsoleSkin),
            StormPlatform.Nss => GetNssPalette(settings.NssConsoleSkin),
            StormPlatform.Msu1 => GetMsu1Palette(settings.Msu1ConsoleSkin),
            _ => GetSnesPalette(settings.SnesConsoleSkin),
        };
    }

    /// <summary>
    /// Computes exact LCD viewport rectangle inside container (width x height), honoring all 5 ScreenPresets:
    /// 0 = Inside 3D Skin, 1 = Max Aspect Fit, 2 = Fullscreen 100% Stretch, 3 = Integer Pixel-Perfect, 4 = Free Custom.
    /// </summary>
    public static Rect ComputeScreenViewport(
        double width,
        double height,
        int nativeW,
        int nativeH,
        StormPlatform platform,
        GbcaAppSettings settings)
    {
        var overlay = settings.GetOverlayProfileForPlatform(platform);
        var custom = overlay.ScreenRect;
        bool rotated = custom != null && (custom.RotationDeg == 90 || custom.RotationDeg == 270);
        double srcW = Math.Max(1, rotated ? nativeH : nativeW);
        double srcH = Math.Max(1, rotated ? nativeW : nativeH);
        double aspect = srcW / srcH;

        int preset = custom?.ScreenPreset ?? 0;

        // 1. Free Custom screen geometry
        if (custom != null && (custom.UseCustom || preset == 4))
        {
            double boxW = Math.Max(80, width * Math.Clamp(custom.WidthFraction, 0.25f, 1.0f));
            double boxH = Math.Max(64, height * Math.Clamp(custom.HeightFraction, 0.20f, 1.0f));
            double cDrawW, cDrawH;
            if (settings.ScaleMode == GbcaScaleMode.StretchFill)
            {
                cDrawW = boxW;
                cDrawH = boxH;
            }
            else if (settings.ScaleMode == GbcaScaleMode.IntegerPixelPerfect)
            {
                int k = Math.Max(1, (int)Math.Floor(Math.Min(boxW / srcW, boxH / srcH)));
                cDrawW = Math.Min(boxW, srcW * k);
                cDrawH = Math.Min(boxH, srcH * k);
            }
            else
            {
                if (boxW / boxH > aspect)
                {
                    cDrawH = boxH;
                    cDrawW = cDrawH * aspect;
                }
                else
                {
                    cDrawW = boxW;
                    cDrawH = cDrawW / aspect;
                }
            }
            double cx = width * Math.Clamp(custom.CenterX, 0.10f, 0.90f);
            double cy = height * Math.Clamp(custom.CenterY, 0.10f, 0.90f);
            double left = Math.Clamp(cx - cDrawW * 0.5, 0, Math.Max(0, width - cDrawW));
            double top = Math.Clamp(cy - cDrawH * 0.5, 0, Math.Max(0, height - cDrawH));
            return new Rect(Math.Round(left), Math.Round(top), Math.Round(cDrawW), Math.Round(cDrawH));
        }

        // 2. Fullscreen 100% edge-to-edge fill
        if (preset == 2)
        {
            return new Rect(0, 0, Math.Round(width), Math.Round(height));
        }

        // 3. Max Aspect Fit (edge-to-edge preserving aspect ratio)
        if (preset == 1)
        {
            double mW, mH;
            if (width / height > aspect)
            {
                mH = height;
                mW = mH * aspect;
            }
            else
            {
                mW = width;
                mH = mW / aspect;
            }
            return new Rect(Math.Round((width - mW) * 0.5), Math.Round((height - mH) * 0.5), Math.Round(mW), Math.Round(mH));
        }

        // 4. Integer Pixel-Perfect centered
        if (preset == 3)
        {
            int k = Math.Max(1, (int)Math.Floor(Math.Min(width / srcW, height / srcH)));
            double pW = Math.Min(width, srcW * k);
            double pH = Math.Min(height, srcH * k);
            return new Rect(Math.Round((width - pW) * 0.5), Math.Round((height - pH) * 0.5), Math.Round(pW), Math.Round(pH));
        }

        // 5. Default Inside 3D Skin (or Bezel / No Skin)
        bool none = IsSkinNone(platform, settings);
        bool hasBezel = overlay.BezelTheme != SystemBezelTheme.None;
        double deckReserve = overlay.ShowControlsDeck ? Math.Clamp(height * 0.25 * Math.Clamp(overlay.Scale, 0.7f, 1.4f), 104, 195) : 14;

        double padX = !none
            ? Math.Clamp(width * 0.08, 28, 120)
            : (hasBezel ? Math.Clamp(width * 0.14, 72, 220) : Math.Clamp(width * 0.06, 28, 110));
        double padTop = !none
            ? Math.Clamp(height * 0.055, 22, 54)
            : (hasBezel && width <= height ? Math.Clamp(height * 0.085, 36, 72) : 14);
        double padBottom = none ? (overlay.ShowControlsDeck ? deckReserve : (hasBezel ? Math.Clamp(height * 0.04, 14, 36) : 12)) : Math.Max(deckReserve, 46);

        double availW = Math.Max(80, width - padX * 2);
        double availH = Math.Max(64, height - padTop - padBottom);

        double drawW, drawH;
        if (settings.ScaleMode == GbcaScaleMode.StretchFill && none)
        {
            drawW = availW;
            drawH = availH;
        }
        else if (settings.ScaleMode == GbcaScaleMode.IntegerPixelPerfect)
        {
            int k = Math.Max(1, (int)Math.Floor(Math.Min(availW / srcW, availH / srcH)));
            drawW = Math.Min(availW, srcW * k);
            drawH = Math.Min(availH, srcH * k);
        }
        else
        {
            if (availW / availH > aspect)
            {
                drawH = availH;
                drawW = drawH * aspect;
            }
            else
            {
                drawW = availW;
                drawH = drawW / aspect;
            }
        }

        double x = Math.Round((width - drawW) * 0.5);
        double y = Math.Round(padTop + (availH - drawH) * 0.5);
        return new Rect(x, y, Math.Round(drawW), Math.Round(drawH));
    }

    public static WriteableBitmap RenderChassisBitmap(
        int width,
        int height,
        Rect screenRect,
        StormPlatform platform,
        ConsoleSkinPalette palette,
        bool nightDimming)
    {
        int w = Math.Max(64, width);
        int h = Math.Max(64, height);
        var wb = new WriteableBitmap(new PixelSize(w, h), new Vector(96, 96), PixelFormat.Bgra8888, AlphaFormat.Premul);

        using var locked = wb.Lock();
        var info = new SKImageInfo(w, h, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var surface = SKSurface.Create(info, locked.Address, locked.RowBytes);
        var canvas = surface.Canvas;
        canvas.Clear(SKColors.Transparent);

        DrawChassis(canvas, w, h, screenRect, platform, palette, nightDimming, isPreview: false);
        canvas.Flush();
        return wb;
    }

    public static WriteableBitmap RenderPreviewBitmap(
        int width,
        int height,
        StormPlatform platform,
        ConsoleSkinPalette palette)
    {
        var wb = new WriteableBitmap(new PixelSize(width, height), new Vector(96, 96), PixelFormat.Bgra8888, AlphaFormat.Premul);
        using var locked = wb.Lock();
        var info = new SKImageInfo(width, height, SKColorType.Bgra8888, SKAlphaType.Premul);
        using var surface = SKSurface.Create(info, locked.Address, locked.RowBytes);
        var canvas = surface.Canvas;
        canvas.Clear(SKColor.Parse("#0B0D16"));

        bool isWide = palette.Form is HardwareShellForm.NssArcade or HardwareShellForm.Msu1Sym or HardwareShellForm.SufamiTurbo;
        double padX = isWide ? width * 0.16 : width * 0.21;
        double padY = height * 0.16;
        var screenRect = new Rect(padX, padY, width - padX * 2, height - padY * 2.35);
        DrawChassis(canvas, width, height, screenRect, platform, palette, nightDimming: false, isPreview: true);
        canvas.Flush();
        return wb;
    }

    private static void DrawChassis(
        SKCanvas canvas,
        int w,
        int h,
        Rect screenRect,
        StormPlatform platform,
        ConsoleSkinPalette p,
        bool nightDimming,
        bool isPreview)
    {
        if (p.DisplayName == "None")
        {
            if (isPreview)
            {
                using var nonePaint = new SKPaint { Color = SKColor.Parse("#334155"), Style = SKPaintStyle.Stroke, StrokeWidth = 2, IsAntialias = true };
                canvas.DrawRoundRect(new SKRoundRect(new SKRect(12, 12, w - 12, h - 12), 10), nonePaint);
                using var txtFont = new SKFont(SKTypeface.Default, 11.5f);
                using var txtPaint = new SKPaint { Color = SKColor.Parse("#E2E8F0"), IsAntialias = true };
                canvas.DrawText(GbcaLoc.T("SkinNoneUpper"), w * 0.5f, h * 0.54f, SKTextAlign.Center, txtFont, txtPaint);
            }
            return;
        }

        float sx = (float)screenRect.X;
        float sy = (float)screenRect.Y;
        float sw = (float)screenRect.Width;
        float sh = (float)screenRect.Height;

        float margin = isPreview ? 6f : 12f;
        float bezelPadX = isPreview ? 11f : Math.Clamp(sw * 0.085f, 18f, 52f);
        float bezelPadTop = isPreview ? 9f : Math.Clamp(sh * 0.075f, 15f, 36f);
        float bezelPadBottom = isPreview ? 13f : Math.Clamp(sh * 0.11f, 22f, 44f);

        float extraSide = p.Form switch
        {
            HardwareShellForm.Msu1Sym or HardwareShellForm.Satellaview => isPreview ? 14f : 40f,
            HardwareShellForm.SufamiTurbo => isPreview ? 12f : 34f,
            HardwareShellForm.NssArcade => isPreview ? 10f : 30f,
            _ => isPreview ? 7f : 24f,
        };
        float shellLeft = Math.Max(margin, sx - bezelPadX - extraSide);
        float shellTop = Math.Max(margin, sy - bezelPadTop - (isPreview ? 5f : 16f));
        float shellRight = Math.Min(w - margin, sx + sw + bezelPadX + extraSide);
        float shellBottom = Math.Min(h - margin, sy + sh + bezelPadBottom + (isPreview ? 16f : 28f));

        float rTL = p.Form switch
        {
            HardwareShellForm.NssArcade => 12f,
            HardwareShellForm.SufamiTurbo => 20f,
            HardwareShellForm.SnesNa or HardwareShellForm.SfcEuro => 24f,
            HardwareShellForm.SnesJr => isPreview ? 18f : 28f,
            _ => 18f,
        };
        float rTR = rTL;
        float rBL = p.Form == HardwareShellForm.SnesNa ? 14f : rTL;
        float rBR = p.Form == HardwareShellForm.SnesNa ? (isPreview ? 22f : 42f) : rTL;

        var shellRect = new SKRect(shellLeft, shellTop, shellRight, shellBottom);
        var shellRr = new SKRoundRect();
        shellRr.SetRectRadii(shellRect, [new SKPoint(rTL, rTL), new SKPoint(rTR, rTR), new SKPoint(rBR, rBR), new SKPoint(rBL, rBL)]);

        // 1. 3D Drop Shadow
        using (var shadowPaint = new SKPaint
        {
            Color = new SKColor(0, 0, 0, 155),
            MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, isPreview ? 4f : 14f),
            IsAntialias = true
        })
        {
            var shRect = shellRect;
            shRect.Offset(0, isPreview ? 2.5f : 8f);
            var shRr = new SKRoundRect();
            shRr.SetRectRadii(shRect, [new SKPoint(rTL, rTL), new SKPoint(rTR, rTR), new SKPoint(rBR, rBR), new SKPoint(rBL, rBL)]);
            canvas.DrawRoundRect(shRr, shadowPaint);
        }

        // 1b. AGB-001 sculpted L/R shoulder bumpers
        if (p.Form is HardwareShellForm.SnesNa or HardwareShellForm.SfcEuro)
        {
            float shoulderW = (shellRight - shellLeft) * 0.22f;
            float shoulderH = isPreview ? 7f : 15f;
            using var shoulderPaint = new SKPaint { Color = p.SecondaryTrim, IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(new SKRect(shellLeft + 8f, shellTop - shoulderH * 0.35f, shellLeft + 8f + shoulderW, shellTop + shoulderH), 8f), shoulderPaint);
            canvas.DrawRoundRect(new SKRoundRect(new SKRect(shellRight - 8f - shoulderW, shellTop - shoulderH * 0.35f, shellRight - 8f, shellTop + shoulderH), 8f), shoulderPaint);
        }

        // 2. Main 3D Metallic / Molded Plastic Shell Body
        using (var bodyPaint = new SKPaint
        {
            IsAntialias = true,
            Shader = SKShader.CreateLinearGradient(
                new SKPoint(shellLeft, shellTop),
                new SKPoint(shellRight, shellBottom),
                p.IsMetallic ? new SKColor[] { p.BodyTop, MixColor(p.BodyTop, SKColors.White, 0.22f), p.BodyBottom } : new SKColor[] { p.BodyTop, p.BodyBottom },
                (float[]?)null,
                SKShaderTileMode.Clamp)
        })
        {
            canvas.DrawRoundRect(shellRr, bodyPaint);
        }

        // 3. Translucent shell internal green/gold PCB, QFP CPU chip, traces & corner screw posts
        if (p.IsTranslucent)
        {
            canvas.Save();
            canvas.ClipRoundRect(shellRr, SKClipOperation.Intersect, true);
            using var pcbFill = new SKPaint { Color = new SKColor(22, 92, 62, 68), IsAntialias = true };
            canvas.DrawRect(new SKRect(shellLeft + 6, shellTop + 6, shellRight - 6, shellBottom - 6), pcbFill);

            using var tracePaint = new SKPaint { Color = new SKColor(235, 198, 92, 85), Style = SKPaintStyle.Stroke, StrokeWidth = isPreview ? 0.9f : 1.5f, IsAntialias = true };
            float step = isPreview ? 12f : 24f;
            for (float tx = shellLeft + 10; tx < shellRight - 10; tx += step)
            {
                canvas.DrawLine(tx, shellTop + 5, tx + 6, shellTop + (isPreview ? 14 : 26), tracePaint);
                canvas.DrawCircle(tx + 6, shellTop + (isPreview ? 14 : 26), isPreview ? 1.2f : 2.3f, tracePaint);
                canvas.DrawLine(tx, shellBottom - 5, tx - 5, shellBottom - (isPreview ? 12 : 22), tracePaint);
            }
            // Internal QFP CPU chip silhouette on bottom left
            using var chipPaint = new SKPaint { Color = new SKColor(15, 18, 24, 95), IsAntialias = true };
            float chipSz = isPreview ? 11f : 24f;
            canvas.DrawRoundRect(new SKRoundRect(new SKRect(shellLeft + 10, shellBottom - chipSz - 6, shellLeft + 10 + chipSz, shellBottom - 6), 2f), chipPaint);

            // Corner screw posts
            using var postPaint = new SKPaint { Color = new SKColor(255, 255, 255, 72), Style = SKPaintStyle.Stroke, StrokeWidth = isPreview ? 1.1f : 2f, IsAntialias = true };
            float pr = isPreview ? 2.5f : 5f;
            canvas.DrawCircle(shellLeft + 10, shellTop + 10, pr, postPaint);
            canvas.DrawCircle(shellRight - 10, shellTop + 10, pr, postPaint);
            canvas.DrawCircle(shellLeft + 10, shellBottom - 10, pr, postPaint);
            canvas.DrawCircle(shellRight - 10, shellBottom - 10, pr, postPaint);
            canvas.Restore();
        }

        // 4. Form-Factor Authentic Hardware Details on Shell
        if (p.Form == HardwareShellForm.SnesNa)
        {
            // Iconic DMG top recessed horizontal channel groove + vertical notches
            float grooveY = shellTop + (isPreview ? 4.5f : 10f);
            using var groovePaint = new SKPaint { Color = new SKColor(0, 0, 0, 58), StrokeWidth = isPreview ? 1.2f : 2.2f, IsAntialias = true };
            canvas.DrawLine(shellLeft + 4, grooveY, shellRight - 4, grooveY, groovePaint);
            canvas.DrawLine(shellLeft + (isPreview ? 14 : 28), shellTop + 1, shellLeft + (isPreview ? 14 : 28), grooveY, groovePaint);
            canvas.DrawLine(shellRight - (isPreview ? 14 : 28), shellTop + 1, shellRight - (isPreview ? 14 : 28), grooveY, groovePaint);
        }
        else if (p.Form == HardwareShellForm.SfcEuro)
        {
            // Dark IR port window at top edge
            float irW = isPreview ? 16f : 36f;
            float irH = isPreview ? 3.5f : 7f;
            using var irPaint = new SKPaint { Color = SKColor.Parse("#1A0B14"), IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(new SKRect(shellRect.MidX - irW * 0.5f, shellTop + 1.5f, shellRect.MidX + irW * 0.5f, shellTop + 1.5f + irH), 3f), irPaint);
        }
        else if (p.Form == HardwareShellForm.Satellaview)
        {
            // SNES lavender ornamental side columns
            using var colPaint = new SKPaint { Color = p.BezelOuter.WithAlpha(90), IsAntialias = true };
            float cw = isPreview ? 6f : 14f;
            canvas.DrawRect(new SKRect(shellLeft + 4, shellTop + 12, shellLeft + 4 + cw, shellBottom - 12), colPaint);
            canvas.DrawRect(new SKRect(shellRight - 4 - cw, shellTop + 12, shellRight - 4, shellBottom - 12), colPaint);
        }
        else if (p.Form == HardwareShellForm.SufamiTurbo)
        {
            // Detachable brushed metallic faceplate frame
            var fpRect = shellRect;
            fpRect.Inflate(isPreview ? -3.5f : -8f, isPreview ? -3.5f : -8f);
            using var fpPaint = new SKPaint { Color = p.BezelOuter, Style = SKPaintStyle.Stroke, StrokeWidth = isPreview ? 2.2f : 4.5f, IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(fpRect, 16f), fpPaint);
        }
        else if (p.Form == HardwareShellForm.NssArcade)
        {
            // Top keychain strap loop recess + IR transceiver window
            float loopW = isPreview ? 12f : 26f;
            float loopH = isPreview ? 3.5f : 7f;
            using var loopPaint = new SKPaint { Color = new SKColor(0, 0, 0, 110), IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(new SKRect(shellRight - loopW - (isPreview ? 10 : 20), shellTop + 2f, shellRight - (isPreview ? 10 : 20), shellTop + 2f + loopH), 3f), loopPaint);
            float irW = isPreview ? 10f : 22f;
            using var irPaint = new SKPaint { Color = SKColor.Parse("#1A0B14"), IsAntialias = true };
            canvas.DrawRoundRect(new SKRoundRect(new SKRect(shellRect.MidX - irW * 0.5f, shellTop + 2f, shellRect.MidX + irW * 0.5f, shellTop + 2f + loopH), 2.5f), irPaint);
        }

        // 5. Outer 3D Bevel Rim
        using (var rimPaint = new SKPaint
        {
            Style = SKPaintStyle.Stroke,
            StrokeWidth = p.IsNeon ? 2.2f : 1.5f,
            IsAntialias = true,
            Color = p.IsNeon ? p.AccentColor : new SKColor(255, 255, 255, 115)
        })
        {
            var inset = shellRect;
            inset.Inflate(-1.5f, -1.5f);
            var inRr = new SKRoundRect();
            inRr.SetRectRadii(inset, [new SKPoint(rTL - 1, rTL - 1), new SKPoint(rTR - 1, rTR - 1), new SKPoint(rBR - 1, rBR - 1), new SKPoint(rBL - 1, rBL - 1)]);
            canvas.DrawRoundRect(inRr, rimPaint);
        }

        // 6. GBA SP 3-segment metallic clamshell hinge + brightness button + 16-hole diamond speaker
        if (p.Form == HardwareShellForm.Msu1Sym)
        {
            float hingeY = shellBottom - (isPreview ? 9f : 16f);
            float hingeH = isPreview ? 5.5f : 11f;
            using var hingePaint = new SKPaint
            {
                Shader = SKShader.CreateLinearGradient(
                    new SKPoint(shellLeft, hingeY - hingeH * 0.5f),
                    new SKPoint(shellLeft, hingeY + hingeH * 0.5f),
                    [new SKColor(255, 255, 255, 145), p.BodyBottom, new SKColor(0, 0, 0, 185)],
                    null,
                    SKShaderTileMode.Clamp),
                IsAntialias = true
            };
            canvas.DrawRoundRect(new SKRoundRect(new SKRect(shellLeft + 8, hingeY - hingeH * 0.5f, shellRight - 8, hingeY + hingeH * 0.5f), hingeH * 0.5f), hingePaint);
            // Two hinge barrel seam lines (3-segment clamshell)
            using var seamPaint = new SKPaint { Color = new SKColor(0, 0, 0, 140), StrokeWidth = isPreview ? 1f : 2f, IsAntialias = true };
            float s1 = shellLeft + (shellRight - shellLeft) * 0.24f;
            float s2 = shellLeft + (shellRight - shellLeft) * 0.76f;
            canvas.DrawLine(s1, hingeY - hingeH * 0.5f, s1, hingeY + hingeH * 0.5f, seamPaint);
            canvas.DrawLine(s2, hingeY - hingeH * 0.5f, s2, hingeY + hingeH * 0.5f, seamPaint);

            // Zelda Triforce gold emblem on Zelda edition
            if (p.DisplayName.Contains("Zelda", StringComparison.OrdinalIgnoreCase))
            {
                using var triPaint = new SKPaint { Color = SKColor.Parse("#FEF08A"), IsAntialias = true };
                float tx = shellRight - (isPreview ? 14f : 28f);
                float ty = shellTop + (isPreview ? 10f : 18f);
                float ts = isPreview ? 3.5f : 6.5f;
                DrawTriangle(canvas, tx, ty - ts, ts, triPaint);
                DrawTriangle(canvas, tx - ts * 0.6f, ty + ts * 0.1f, ts, triPaint);
                DrawTriangle(canvas, tx + ts * 0.6f, ty + ts * 0.1f, ts, triPaint);
            }
        }

        // 7. Recessed Screen Lens Bezel
        var bezelRect = new SKRect(sx - bezelPadX, sy - bezelPadTop, sx + sw + bezelPadX, sy + sh + bezelPadBottom);
        float bezelBr = p.Form == HardwareShellForm.SnesNa ? (isPreview ? 16f : 28f) : 12f;
        var bezelRr = new SKRoundRect();
        bezelRr.SetRectRadii(bezelRect, [new SKPoint(12f, 12f), new SKPoint(12f, 12f), new SKPoint(bezelBr, bezelBr), new SKPoint(12f, 12f)]);

        using (var bezelPaint = new SKPaint { Color = p.BezelInner, IsAntialias = true })
        {
            canvas.DrawRoundRect(bezelRr, bezelPaint);
        }
        using (var bezelRim = new SKPaint
        {
            Color = p.Form == HardwareShellForm.Satellaview ? SKColor.Parse("#2DD4BF") : (p.IsNeon ? p.AccentColor : p.BezelOuter),
            Style = SKPaintStyle.Stroke,
            StrokeWidth = p.Form is HardwareShellForm.Msu1Sym or HardwareShellForm.Satellaview or HardwareShellForm.Aurora ? 2.2f : 1.5f,
            IsAntialias = true
        })
        {
            canvas.DrawRoundRect(bezelRr, bezelRim);
        }

        // DMG iconic twin magenta + navy stripes across top of bezel
        if (p.Form == HardwareShellForm.SnesNa)
        {
            float stY1 = bezelRect.Top + (isPreview ? 3.2f : 7f);
            float stY2 = stY1 + (isPreview ? 2.2f : 4.2f);
            using var sMag = new SKPaint { Color = p.AccentColor, StrokeWidth = isPreview ? 1.3f : 2.3f, IsAntialias = true };
            using var sNav = new SKPaint { Color = p.SecondaryTrim, StrokeWidth = isPreview ? 1.3f : 2.3f, IsAntialias = true };
            canvas.DrawLine(bezelRect.Left + 8, stY1, bezelRect.Right - 8, stY1, sMag);
            canvas.DrawLine(bezelRect.Left + 8, stY2, bezelRect.Right - 8, stY2, sNav);
        }
        // GBA SP 4 corner rubber screen bumpers
        else if (p.Form == HardwareShellForm.Msu1Sym)
        {
            using var bumpPaint = new SKPaint { Color = new SKColor(28, 30, 36, 220), IsAntialias = true };
            float br = isPreview ? 1.8f : 3.6f;
            canvas.DrawCircle(bezelRect.Left + 6, bezelRect.Top + 6, br, bumpPaint);
            canvas.DrawCircle(bezelRect.Right - 6, bezelRect.Top + 6, br, bumpPaint);
            canvas.DrawCircle(bezelRect.Left + 6, bezelRect.Bottom - 6, br, bumpPaint);
            canvas.DrawCircle(bezelRect.Right - 6, bezelRect.Bottom - 6, br, bumpPaint);
        }

        // 8. Power LED (dual Power + Charge LEDs on GBA SP)
        float ledX = p.Form == HardwareShellForm.Msu1Sym ? bezelRect.Right - (isPreview ? 7f : 15f) : bezelRect.Left + (isPreview ? 5.5f : 13f);
        float ledY = bezelRect.Top + bezelRect.Height * 0.34f;
        SKColor ledCol = nightDimming ? p.PowerLedColor.WithAlpha(110) : p.PowerLedColor;

        using (var glowPaint = new SKPaint
        {
            Color = ledCol.WithAlpha(nightDimming ? (byte)55 : (byte)165),
            MaskFilter = SKMaskFilter.CreateBlur(SKBlurStyle.Normal, isPreview ? 2.5f : 6.5f),
            IsAntialias = true
        })
        {
            canvas.DrawCircle(ledX, ledY, isPreview ? 3.2f : 6.5f, glowPaint);
        }
        using (var ledCore = new SKPaint { Color = ledCol, IsAntialias = true })
        {
            canvas.DrawCircle(ledX, ledY, isPreview ? 1.6f : 3.1f, ledCore);
        }
        if (p.Form == HardwareShellForm.Msu1Sym)
        {
            using var chgCore = new SKPaint { Color = SKColor.Parse("#F59E0B").WithAlpha(180), IsAntialias = true };
            canvas.DrawCircle(ledX, ledY + (isPreview ? 5.5f : 11f), isPreview ? 1.3f : 2.5f, chgCore);
        }

        // 9. Authentic Branding inside bottom bezel
        float brandSize = isPreview ? 6.8f : Math.Clamp(bezelPadBottom * 0.44f, 11f, 16f);
        float brandY = bezelRect.Bottom - (isPreview ? 3.5f : bezelPadBottom * 0.28f);
        using (var brandTypeface = SKTypeface.FromFamilyName("Segoe UI", SKFontStyleWeight.Bold, SKFontStyleWidth.Normal, SKFontStyleSlant.Italic))
        using (var brandFont = new SKFont(brandTypeface, brandSize))
        using (var brandPaint = new SKPaint { Color = p.TextColor, IsAntialias = true })
        {
            canvas.DrawText(p.BrandTitle, bezelRect.MidX, brandY, SKTextAlign.Center, brandFont, brandPaint);
        }

        // 10. Recessed LCD Cutout / Preview Screen Mockup
        var lcdRect = new SKRect(sx, sy, sx + sw, sy + sh);
        if (isPreview)
        {
            using var lcdFill = new SKPaint
            {
                Shader = SKShader.CreateLinearGradient(
                    new SKPoint(lcdRect.Left, lcdRect.Top),
                    new SKPoint(lcdRect.Right, lcdRect.Bottom),
                    [SKColor.Parse("#1E3A5F"), SKColor.Parse("#0F172A")],
                    null,
                    SKShaderTileMode.Clamp),
                IsAntialias = true
            };
            canvas.DrawRect(lcdRect, lcdFill);
            using var dotFont = new SKFont(SKTypeface.Default, 8.5f);
            using var dotPaint = new SKPaint { Color = p.AccentColor, IsAntialias = true };
            string platCode = platform switch
            {
                StormPlatform.Satellaview => "BS-X", StormPlatform.SufamiTurbo => "SUFAMI", StormPlatform.Msu1 => "MSU-1",
                _ => platform.ToString().ToUpperInvariant(),
            };
            canvas.DrawText(platCode, lcdRect.MidX, lcdRect.MidY + 3f, SKTextAlign.Center, dotFont, dotPaint);
        }
        else
        {
            using var lcdCutout = new SKPaint { Color = SKColor.Parse("#05060A"), IsAntialias = false };
            canvas.DrawRect(lcdRect, lcdCutout);
        }

        // 11. Authentic Speaker Grilles (6 diagonal slits on DMG, dot-matrix on GBC, 16-hole diamond on GBA SP)
        if (!isPreview)
        {
            using var spPaint = new SKPaint { Color = new SKColor(0, 0, 0, 145), StrokeWidth = 2.8f, StrokeCap = SKStrokeCap.Round, IsAntialias = true };
            if (p.Form == HardwareShellForm.Satellaview)
            {
                float gx = shellRight - 46f;
                float gy = shellBottom - 22f;
                for (int r = 0; r < 3; r++)
                    for (int c = 0; c < 5; c++)
                        canvas.DrawCircle(gx + c * 6.5f, gy + r * 5.5f, 1.5f, spPaint);
            }
            else if (p.Form == HardwareShellForm.Msu1Sym)
            {
                // 4x4 diamond 16-hole speaker grille
                float gx = shellRect.MidX;
                float gy = shellBottom - 36f;
                for (int r = 0; r < 4; r++)
                    for (int c = 0; c < 4; c++)
                        canvas.DrawCircle(gx + (c - 1.5f) * 5.2f, gy + (r - 1.5f) * 5.2f, 1.3f, spPaint);
            }
            else if (p.Form == HardwareShellForm.NssArcade)
            {
                // Compact 3-dot triangular piezo speaker cluster
                float gx = shellRight - 36f;
                float gy = shellBottom - 18f;
                canvas.DrawCircle(gx, gy, 1.8f, spPaint);
                canvas.DrawCircle(gx + 8f, gy, 1.8f, spPaint);
                canvas.DrawCircle(gx + 4f, gy + 6.5f, 1.8f, spPaint);
            }
            else
            {
                float spX = shellRight - 54f;
                float spY = shellBottom - 22f;
                for (int i = 0; i < 6; i++)
                {
                    float ox = i * 7.2f;
                    canvas.DrawLine(spX + ox, spY, spX + ox + 5f, spY + 12f, spPaint);
                }
            }
        }

        // 12. Optional Night Dimming Veil
        if (nightDimming && !isPreview)
        {
            using var dimPaint = new SKPaint { Color = new SKColor(4, 6, 12, 105), IsAntialias = true };
            canvas.DrawRoundRect(shellRr, dimPaint);
        }
    }

    private static void DrawTriangle(SKCanvas canvas, float cx, float cy, float size, SKPaint paint)
    {
        using var path = new SKPath();
        path.MoveTo(cx, cy - size * 0.55f);
        path.LineTo(cx - size * 0.55f, cy + size * 0.45f);
        path.LineTo(cx + size * 0.55f, cy + size * 0.45f);
        path.Close();
        canvas.DrawPath(path, paint);
    }

    private static SKColor MixColor(SKColor a, SKColor b, float t) => new(
        (byte)(a.Red + (b.Red - a.Red) * t),
        (byte)(a.Green + (b.Green - a.Green) * t),
        (byte)(a.Blue + (b.Blue - a.Blue) * t),
        a.Alpha);
}
