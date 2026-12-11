using System;
using System.Collections.Generic;
using System.IO;

namespace StormSnes.Core.Configuration;

public static class ArcadeTitleResolver
{
    private static readonly Dictionary<string, string> s_titles = new(StringComparer.OrdinalIgnoreCase)
    {
        ["nss_actr"] = "ActRaiser",
        ["nss_adam"] = "The Addams Family",
        ["nss_aten"] = "David Crane's Amazing Tennis",
        ["nss_con3"] = "Contra III: The Alien Wars",
        ["nss_fzer"] = "F-Zero",
        ["nss_lwep"] = "Lethal Weapon",
        ["nss_ncaa"] = "NCAA Basketball",
        ["nss_rob3"] = "Robocop 3",
        ["nss_skin"] = "Irem Skins Game",
        ["nss_smw"] = "Super Mario World",
        ["nss_ssoc"] = "Super Soccer",
        ["nss_sten"] = "Super Tennis",
    };

    public static string? ResolveOrNull(string? fileNameOrStem)
    {
        if (string.IsNullOrWhiteSpace(fileNameOrStem)) return null;
        string stem = Path.GetFileNameWithoutExtension(fileNameOrStem).Trim();
        if (stem.Length == 0) return null;
        if (s_titles.TryGetValue(stem, out string? exact)) return exact;
        int cut = stem.IndexOfAny(['(', '[']);
        if (cut > 0)
        {
            string baseStem = stem[..cut].Trim();
            if (baseStem.Length > 0 && s_titles.TryGetValue(baseStem, out string? mapped)) return mapped;
        }
        return null;
    }
}
