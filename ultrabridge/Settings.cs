// UltraBridge, part four: Ultracraft's settings screen (in Minecraft) acting on ULTRAKILL.
//
// - OPTS: how long impact frames last (0.1x to 3x of ULTRAKILL's own).
// - UKPREF key type:value: one of ULTRAKILL's own settings (mouse sensitivity, field of view, screen shake...) as
//   Ultracraft plays it. It is answered in place of the stored one while ULTRAKILL runs and never written into its
//   settings files, so ULTRAKILL on its own stays as the player set it. UKPREFS reports the stored ones.
// - QUIT: Minecraft closed, and it started this ULTRAKILL.

using System;
using System.Collections.Generic;
using System.Globalization;
using System.Text;
using HarmonyLib;
using UnityEngine;

namespace UltraBridge
{
    public partial class Bridge
    {
        /// <summary>V1's explosions reach ULTRAKILL as a fist hit, as the old version had it (an Idol falls to a
        /// blast the way it falls to a punch). Off: they arrive as explosions.</summary>
        public static bool NukesHitAsMelee = true;

        /// <summary>Holding the sneak key in midair stops V1 dead: the horizontal speed is taken away and the body
        /// stays where it is until the key is let go. Off by default - it reads as a bug the first time it happens,
        /// because nothing in Minecraft stops a falling player. On: the sneak's ledge rule as it was before, which
        /// cannot tell a body in the air from one stepping off a block.</summary>
        public static bool AirSneakHold;

        /// <summary>One blue punch parries everything it can reach in that frame, rather than the first thing it
        /// happened to touch. ULTRAKILL stops at the first target (Punch.cs:549-560), and the order it walks the
        /// colliders in is not defined, so a sawblade and an enemy's parryable blow in the same frame would take
        /// turns swallowing each other. On by default: it is what the parry is for.</summary>
        public static bool ParryEverything = true;

        /// <summary>Impact frames (TimeController.HitStop/TrueStop) last this many times as long.</summary>
        public static float ImpactScale = 1f;

        /// <summary>ULTRAKILL settings Ultracraft has set: answered in place of PrefsManager's own.</summary>
        public static readonly Dictionary<string, object> PrefOverrides = new Dictionary<string, object>();
        /// <summary>Set while reading ULTRAKILL's own stored settings (UKPREFS), past the overrides.</summary>
        public static bool ReadingStoredPrefs;

        // the settings Minecraft's screen shows, with their types (f float, i int, b bool; l = a local pref)
        static readonly string[][] ReportedPrefs =
        {
            new[] { "difficulty", "i" }, new[] { "mouseSensitivity", "fl" }, new[] { "fieldOfView", "f" }, new[] { "screenShake", "f" }, new[] { "cameraTilt", "b" },
            new[] { "parryFlash", "b" }, new[] { "weaponHoldPosition", "i" }, new[] { "mouseReverseY", "b" }, new[] { "bloodEnabled", "bl" },
            new[] { "allVolume", "f" }, new[] { "musicVolume", "f" }, new[] { "outlineThickness", "i" },
        };

        void HandleSettings(string cmd, string rest)
        {
            switch (cmd)
            {
                case "OPTS":
                    // OPTS key=value ...
                    foreach (var kv in rest.Split(' '))
                    {
                        var p = kv.Split('=');
                        if (p.Length != 2) continue;
                        if (p[0] == "impact" && float.TryParse(p[1], NumberStyles.Float, CultureInfo.InvariantCulture, out var f)) ImpactScale = Mathf.Clamp(f, 0.1f, 3f);
                        // how often ULTRAKILL draws: every frame it draws costs the graphics card Minecraft needs too
                        if (p[0] == "fps" && int.TryParse(p[1], out var fps)) FpsCap = Mathf.Clamp(fps, 30, 240);
                        if (p[0] == "lowlat") LowLatency = p[1] == "1";
                        if (p[0] == "fx" && int.TryParse(p[1], out var fx)) SetEffects(fx);
                        if (p[0] == "gore") ExtraGore = p[1] == "1";
                        if (p[0] == "stains") SetStains(p[1] == "1");
                        if (p[0] == "pool") Bridge.PoolCeiling = p[1] == "1";
                        if (p[0] == "nukeMelee") NukesHitAsMelee = p[1] == "1";
                        if (p[0] == "airSneakHold") AirSneakHold = p[1] == "1";
                        if (p[0] == "parryEverything") ParryEverything = p[1] == "1";
                    }
                    break;
                case "VIEW":
                    // VIEW 0|1|2: Minecraft's camera is first person, behind V1 or in front (F5)
                    SetView(int.TryParse(rest.Trim(), out var view) ? view : 0);
                    break;
                case "COMBATTEST":
                    Net.Send("COMBATTEST " + CombatTest(rest.Trim()));
                    break;
                case "ARMINFO":
                    Net.Send("ARMINFO " + ArmInfo());
                    break;
                case "STEVE":
                case "STEVECAM":
                case "STEVEPOS":
                    HandleSteve(cmd, rest);
                    break;
                case "UKBIND":
                {
                    // UKBIND Map/Action[/part] <glfw key | -1-mouse button | ->: rebind one of ULTRAKILL's controls (runtime only)
                    var a = rest.Trim().Split(' ');
                    if (a.Length >= 2) { PendingBinds[a[0]] = a[1]; if (levelPrepared) ApplyBinds(); }
                    break;
                }
                case "SKY":
                    HandleSky(rest);
                    break;
                case "GUN":
                {
                    // GUN <slot 1-6> <colour 0 blue, 1 green, 2 red> [version 1 standard, 2 alternate]: a weapon's own
                    // key (Minecraft's ULTRAKILL Controls). The version is left out for weapons with no alternate.
                    var a = rest.Trim().Split(' ');
                    if (a.Length >= 2 && levelPrepared)
                    {
                        int slot = int.Parse(a[0]), colour = int.Parse(a[1]);
                        int version = a.Length > 2 ? int.Parse(a[2]) : -1;
                        Net.Send("GUNINFO " + SwitchToGun(slot, colour, version));
                    }
                    break;
                }
                case "BINDASK":
                {
                    // BINDASK Map/Action[/part];...: drop Ultracraft's runtime overrides for these actions and report
                    // ULTRAKILL's own bindings (b.path), so syncing adopts ULTRAKILL's real controls instead of
                    // echoing back our own overrides.
                    var im = levelPrepared ? MonoSingleton<InputManager>.Instance : null;
                    var asset = im != null && im.InputSource != null ? im.InputSource.Actions.asset : null;
                    if (asset == null) break;
                    var sb = new System.Text.StringBuilder("BINDKEYS ");
                    foreach (var name in rest.Trim().Split(';'))
                    {
                        PendingBinds.Remove(name);
                        var parts = name.Split('/');
                        if (parts.Length < 2) continue;
                        var action = FindAction(asset, parts[0] + "/" + parts[1]);
                        string part = parts.Length > 2 ? parts[2] : null;
                        string code = "-";
                        if (action != null)
                        {
                            if (part == null)
                            {
                                for (int i = action.bindings.Count - 1; i >= 0; i--)
                                    if (action.bindings[i].name == AddedBindName)
                                        UnityEngine.InputSystem.InputActionSetupExtensions.ChangeBinding(action, i).Erase();
                            }
                            for (int i = 0; i < action.bindings.Count; i++)
                            {
                                var b = action.bindings[i];
                                if (b.isComposite || b.name == AddedBindName) continue;
                                if (part != null ? !(b.isPartOfComposite && b.name == part) : b.isPartOfComposite) continue;
                                var p = b.path ?? "";
                                if (!p.StartsWith("<Keyboard>") && !p.StartsWith("<Mouse>")) continue;
                                if (!string.IsNullOrEmpty(b.overridePath))
                                    UnityEngine.InputSystem.InputActionRebindingExtensions.RemoveBindingOverride(action, i);
                                if (code == "-")
                                {
                                    if (p.StartsWith("<Keyboard>/")) { int g = KeyCodeOf(p.Substring(11)); if (g != -999) code = g.ToString(); }
                                    else if (p.StartsWith("<Mouse>/")) { int m = MouseCodeOf(p.Substring(8)); if (m != -999) code = m.ToString(); }
                                }
                            }
                        }
                        sb.Append(name).Append('=').Append(code).Append(';');
                    }
                    Net.Send(sb.ToString());
                    break;
                }
                case "BINDINFO":
                {
                    // debug: where ULTRAKILL's controls are bound now (overrides included)
                    var im = levelPrepared ? MonoSingleton<InputManager>.Instance : null;
                    var asset = im != null && im.InputSource != null ? im.InputSource.Actions.asset : null;
                    var sb = new System.Text.StringBuilder("BINDINFO pending=" + PendingBinds.Count);
                    if (asset != null)
                        foreach (var name in new[] { "Movement/Move", "Movement/Jump", "Movement/Dodge", "Fist/Punch", "Weapon/PrimaryFire", "Weapon/Revolver" })
                        {
                            var act = FindAction(asset, name);
                            if (act == null) continue;
                            sb.Append(" | ").Append(name).Append(':');
                            foreach (var b in act.bindings) if (!b.isComposite && b.effectivePath.StartsWith("<")) sb.Append(' ').Append(b.name).Append('=').Append(b.effectivePath);
                        }
                    Net.Send(sb.ToString());
                    break;
                }
                case "UKPREF":
                {
                    // UKPREF key type:value
                    var a = rest.Split(' ');
                    if (a.Length < 2 || a[1].Length < 3 || a[1][1] != ':') break;
                    string key = a[0], v = a[1].Substring(2);
                    object value;
                    switch (a[1][0])
                    {
                        case 'f': value = float.Parse(v, CultureInfo.InvariantCulture); break;
                        case 'i': value = int.Parse(v, CultureInfo.InvariantCulture); break;
                        case 'b': value = v == "true" || v == "1"; break;
                        default: return;
                    }
                    PrefOverrides[key] = value;
                    ApplyPref(key, value);
                    break;
                }
                case "CHEAT":
                    HandleCheat(rest);
                    break;
                case "MUSIC":
                case "MUSICOPTS":
                case "MUSICMUTE":
                case "GRINDMUSIC":
                case "YOURS":
                case "THEME":
                    HandleMusic(cmd, rest);
                    break;
                case "MUSICINFO":
                    Net.Send(MusicInfo());
                    break;
                case "ADDSTYLE":
                    // debug: ADDSTYLE n: style points, as if earned
                    MonoSingleton<StyleHUD>.Instance?.AddPoints(int.Parse(rest.Trim()), "ultrakill.kill", null, null);
                    break;
                case "QUIT":
                    Plugin.Log.LogInfo("Minecraft closed: quitting");
                    Application.Quit();
                    break;
                default:
                    HandleMultiplayer(cmd, rest);
                    break;
            }
        }

        /// <summary>Everything listening for that setting hears it changed, as if set in ULTRAKILL's own menu.</summary>
        void ApplyPref(string key, object value)
        {
            if (!levelPrepared) return;
            try
            {
                if (key == "mouseSensitivity" && value is float s)
                {
                    var opm = MonoSingleton<OptionsManager>.Instance;
                    if (opm != null) opm.mouseSensitivity = s;
                }
                if (key == "difficulty" && value is int d)
                {
                    // V1 took its difficulty in Start: its full health (200 on Harmless) follows now; enemies take it
                    // as they spawn
                    var nm = MonoSingleton<NewMovement>.Instance;
                    if (nm != null)
                    {
                        NmDifficulty(nm) = d;
                        // the bar itself moved (400 on the usual 100, 800 on Harmless), so resize rather than clip
                        // back to the difficulty's own full health - SyncMax keeps V1's share of the bar
                        SyncMax(nm);
                        lastHp = -1;
                        Plugin.Log.LogInfo("ULTRAKILL difficulty " + d + ": V1's full health " + MaxHp(nm));
                    }
                }
                PrefsManager.onPrefChanged?.Invoke(key, value);
            }
            catch (Exception e) { Plugin.Log.LogWarning("setting " + key + ": " + e.Message); }
        }

        /// <summary>The level is ready: every setting Ultracraft has made applies (again), and Minecraft hears the
        /// stored ones for its settings screen.</summary>
        static readonly Dictionary<string, string> PendingBinds = new Dictionary<string, string>();
        const string AddedBindName = "uc_added";

        /// <summary>The name ULTRAKILL knows a weapon by, from the slot and colour its key is for: the shop's own
        /// layout, fixed by GunSetter.CheckWeapon. A null entry is a weapon with no alternate.</summary>
        static readonly string[][] GunNames =
        {
            // ULTRAKILL's revolver order is blue=rev0, green(Marksman)=rev2, red(Sharpshooter)=rev1
            new[] { "rev0", "rev2", "rev1" },
            new[] { "sho0", "sho1", "sho2" },
            new[] { "nai0", "nai1", "nai2" },
            new[] { "rai0", "rai1", "rai2" },
            new[] { "rock0", "rock1", "rock2" },
        };

        /// <summary>The weapon a slot's colour is, or null when there is no such weapon in the layout.</summary>
        static string GunName(int slot, int colour) =>
            slot >= 1 && slot <= GunNames.Length && colour >= 0 && colour < GunNames[slot - 1].Length ? GunNames[slot - 1][colour] : null;

        /// <summary>Straight to one weapon: the variant in that slot with that colour (whichever version, Alternate or
        /// not, V1 has out). Nothing if V1 doesn't own it, or it's already in hand.</summary>
        string SwitchToGun(int slot, int colour) => SwitchToGun(slot, colour, -1);

        /// <summary>Straight to one weapon, in a chosen version: -1 keeps whichever version the shop equipped, 1 and 2
        /// are the standard and the alternate. The version is a key's own, alive while V1 holds that weapon.</summary>
        string SwitchToGun(int slot, int colour, int version)
        {
            string name = GunName(slot, colour);
            if (version > 0)
            {
                if (name == null) return "no such weapon";
                // the alternate is a shop item of its own: without it the key has nothing to hand over
                if (version == 2 && !Owns(name.Substring(0, name.Length - 1) + "alt")) return "no alternate owned";
                // already the version asked for, by the shop or by an earlier press: nothing to rebuild
                if (Bridge.EquipOf("weapon." + name) != version) SetTempVersion("weapon." + name, version);
            }
            return SwitchToGunNow(slot, colour);
        }

        /// <summary>The switching itself, after the version is settled.</summary>
        string SwitchToGunNow(int slot, int colour)
        {
            var gc = MonoSingleton<GunControl>.Instance;
            if (gc == null || slot < 1 || slot > gc.slots.Count) return "no slot";
            var list = gc.slots[slot - 1];
            var seen = new System.Text.StringBuilder();
            for (int i = 0; i < list.Count; i++)
            {
                var icon = list[i] != null ? list[i].GetComponentInChildren<WeaponIcon>(true) : null;
                int c = icon != null && icon.weaponDescriptor != null ? (int)icon.weaponDescriptor.variationColor : -1;
                seen.Append(list[i] != null ? list[i].name : "null").Append('=').Append(c).Append(' ');
                if (c != colour) continue;
                if (gc.currentSlotIndex == slot && gc.currentVariationIndex == i && gc.currentWeapon == list[i]) return "already " + seen;
                // a gun key's own switch keeps the version it just set
                GunKeySwitch.Switching = true;
                try { gc.SwitchWeapon(slot, i); }
                finally { GunKeySwitch.Switching = false; }
                return "switched to " + i + " (" + seen + ")";
            }
            return "none of " + seen;
        }

        /// <summary>The rebound controls as overrides on ULTRAKILL's own bindings (never saved to its files).</summary>
        /// <summary>ULTRAKILL's asset names its actions the way the pause menu shows them ("Primary Fire", "Punch
        /// (Feedbacker)"), not the generated code's names ("PrimaryFire"): match without spaces, punctuation or case.</summary>
        static string ActionKey(string s)
        {
            var sb = new System.Text.StringBuilder(s.Length);
            foreach (char c in s) if (char.IsLetterOrDigit(c)) sb.Append(char.ToLowerInvariant(c));
            return sb.ToString();
        }

        static UnityEngine.InputSystem.InputAction FindAction(UnityEngine.InputSystem.InputActionAsset asset, string full)
        {
            var exact = asset.FindAction(full);
            if (exact != null) return exact;
            int slash = full.IndexOf('/');
            if (slash <= 0) return null;
            var map = asset.FindActionMap(full.Substring(0, slash), false);
            if (map == null) return null;
            string want = ActionKey(full.Substring(slash + 1));
            foreach (var a in map.actions) if (ActionKey(a.name) == want) return a;
            return null;
        }

        /// <summary>GLFW code of what a "<Keyboard>/name" binding points at, or -999.</summary>
        static int KeyCodeOf(string control)
        {
            // single letters and digits are their own GLFW codes; Enum.TryParse would read "1" as the *number* 1
            // (Key.Space), which put the revolver on Space, the shotgun on Enter and the nailgun on Tab
            if (control.Length == 1 && (char.IsLetter(control[0]) || char.IsDigit(control[0])))
                return char.ToUpperInvariant(control[0]);

            // ask the keyboard device for the control first
            var kb = UnityEngine.InputSystem.InputSystem.GetDevice<UnityEngine.InputSystem.Keyboard>();
            var ctrl = kb != null ? UnityEngine.InputSystem.InputControlPath.TryFindControl(kb, control) : null;
            if (ctrl is UnityEngine.InputSystem.Controls.KeyControl kc) return GlfwOf(kc.keyCode);
            if (!System.Enum.TryParse<UnityEngine.InputSystem.Key>(control, true, out var key)) return -999;
            return GlfwOf(key);
        }

        static int GlfwOf(UnityEngine.InputSystem.Key key)
        {
            if (key == UnityEngine.InputSystem.Key.None) return -999;
            for (int g = 0; g <= 348; g++) if (GlfwKey(g) == key) return g;
            return -999;
        }

        /// <summary>Minecraft's mouse codes: -1 left, -2 right, -3 middle, -4 back, -5 forward; -999 otherwise.</summary>
        static int MouseCodeOf(string control) => control switch
        {
            "leftButton" => -1,
            "rightButton" => -2,
            "middleButton" => -3,
            "backButton" => -4,
            "forwardButton" => -5,
            _ => -999
        };

        void ApplyBinds()
        {
            var im = MonoSingleton<InputManager>.Instance;
            var asset = im != null && im.InputSource != null ? im.InputSource.Actions.asset : null;
            if (asset == null) return;
            foreach (var kv in PendingBinds)
            {
                try
                {
                    var parts = kv.Key.Split('/');
                    if (parts.Length < 2) continue;
                    var action = FindAction(asset, parts[0] + "/" + parts[1]);
                    if (action == null) continue;
                    string part = parts.Length > 2 ? parts[2] : null;
                    string path = null;
                    if (kv.Value != "-" && int.TryParse(kv.Value, out var code))
                    {
                        // GLFW's side buttons are X1 (back) and X2 (forward), numbered 3 and 4; Minecraft stores a button as
                        // -1 - its GLFW number
                        if (code < 0) path = "<Mouse>/" + (code == -1 ? "leftButton" : code == -2 ? "rightButton" : code == -3 ? "middleButton" :
                            code == -4 ? "backButton" : code == -5 ? "forwardButton" : "middleButton");
                        else
                        {
                            var key = GlfwKey(code);
                            var kb = UnityEngine.InputSystem.InputSystem.GetDevice<UnityEngine.InputSystem.Keyboard>();
                            if (key != UnityEngine.InputSystem.Key.None && kb != null) path = "<Keyboard>/" + kb[key].name;
                        }
                    }
                    int nativeIdx = -1, addedIdx = -1;
                    for (int i = 0; i < action.bindings.Count; i++)
                    {
                        var b = action.bindings[i];
                        if (b.isComposite) continue;
                        if (part != null ? !(b.isPartOfComposite && b.name == part) : b.isPartOfComposite) continue;
                        if (b.name == AddedBindName) { if (addedIdx < 0) addedIdx = i; continue; }
                        var p = b.path ?? "";
                        if (!p.StartsWith("<Keyboard>") && !p.StartsWith("<Mouse>")) continue;
                        if (nativeIdx < 0) nativeIdx = i;
                    }
                    if (nativeIdx >= 0)
                    {
                        if (addedIdx >= 0)
                        {
                            UnityEngine.InputSystem.InputActionSetupExtensions.ChangeBinding(action, addedIdx).Erase();
                            if (addedIdx < nativeIdx) nativeIdx--;
                        }
                        if (path == null) UnityEngine.InputSystem.InputActionRebindingExtensions.RemoveBindingOverride(action, nativeIdx);
                        else UnityEngine.InputSystem.InputActionRebindingExtensions.ApplyBindingOverride(action, nativeIdx, path);
                    }
                    else if (part == null)
                    {
                        // an action ULTRAKILL leaves without a keyboard binding (the two forced-fist punches are unbound by
                        // default): manage a tagged runtime slot (groups=null so UK never saves it) that Reset/Sync can erase
                        if (path == null)
                        {
                            if (addedIdx >= 0) UnityEngine.InputSystem.InputActionSetupExtensions.ChangeBinding(action, addedIdx).Erase();
                        }
                        else if (addedIdx >= 0)
                        {
                            UnityEngine.InputSystem.InputActionSetupExtensions.ChangeBinding(action, addedIdx).WithPath(path);
                        }
                        else
                        {
                            UnityEngine.InputSystem.InputActionSetupExtensions.AddBinding(action, new UnityEngine.InputSystem.InputBinding
                            {
                                path = path,
                                name = AddedBindName
                            });
                        }
                    }
                }
                catch (Exception e) { Plugin.Log.LogWarning("bind " + kv.Key + ": " + e.Message); }
            }
        }

        void PrefsOnReady()
        {
            ApplyBinds();
            foreach (var kv in PrefOverrides) ApplyPref(kv.Key, kv.Value);
            ApplyCheats();
            ReapplyView();
            rankSent = -1;
            if (Net.Connected) SendSongs();
            MusicChanged();
            var pm = MonoSingleton<PrefsManager>.Instance;
            if (pm == null) return;
            var sb = new StringBuilder("UKPREFS ");
            ReadingStoredPrefs = true;
            try
            {
                foreach (var p in ReportedPrefs)
                {
                    bool local = p[1].Length > 1;
                    string v;
                    switch (p[1][0])
                    {
                        case 'f': v = "f:" + S(local ? pm.GetFloatLocal(p[0]) : pm.GetFloat(p[0])); break;
                        case 'i': v = "i:" + (local ? pm.GetIntLocal(p[0]) : pm.GetInt(p[0])); break;
                        default: v = "b:" + ((local ? pm.GetBoolLocal(p[0]) : pm.GetBool(p[0])) ? "true" : "false"); break;
                    }
                    sb.Append(p[0]).Append('=').Append(v).Append(';');
                }
            }
            catch (Exception e) { Plugin.Log.LogWarning("UKPREFS: " + e.Message); }
            finally { ReadingStoredPrefs = false; }
            Net.Send(sb.ToString());
        }
    }

    /// <summary>ULTRAKILL asks for a setting: Ultracraft's, if it set one.</summary>
    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.GetFloat))]
    static class PrefFloat
    {
        static void Postfix(string key, ref float __result)
        {
            if (!Bridge.ReadingStoredPrefs && Bridge.PrefOverrides.TryGetValue(key, out var v) && v is float f) __result = f;
        }
    }

    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.GetFloatLocal))]
    static class PrefFloatLocal
    {
        static void Postfix(string key, ref float __result)
        {
            if (!Bridge.ReadingStoredPrefs && Bridge.PrefOverrides.TryGetValue(key, out var v) && v is float f) __result = f;
        }
    }

    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.GetInt))]
    static class PrefInt
    {
        static void Postfix(string key, ref int __result)
        {
            if (Bridge.ReadingStoredPrefs) return;
            if (Bridge.PrefOverrides.TryGetValue(key, out var v) && v is int i) __result = i;
            // which weapons are equipped (and as the alternate) is this world's
            else if (Bridge.AllWeapons && Bridge.IsEquipKey(key)) __result = Bridge.EquipOf(key);
        }
    }

    /// <summary>The shop's equip arrows, its purchases and the Alternate button set what's equipped in this world (EQUIP):
    /// never in ULTRAKILL's own settings.</summary>
    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.SetInt))]
    static class WorldEquip
    {
        static bool Prefix(string key, int content)
        {
            if (!Bridge.AllWeapons || !Bridge.IsEquipKey(key)) return true;
            Bridge.I?.SetEquip(key, content);
            return false;
        }
    }

    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.GetIntLocal))]
    static class PrefIntLocal
    {
        static void Postfix(string key, ref int __result)
        {
            if (!Bridge.ReadingStoredPrefs && Bridge.PrefOverrides.TryGetValue(key, out var v) && v is int i) __result = i;
        }
    }

    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.GetBool))]
    static class PrefBool
    {
        static void Postfix(string key, bool fallback, ref bool __result)
        {
            if (Bridge.ReadingStoredPrefs) return;
            if (Bridge.PrefOverrides.TryGetValue(key, out var v) && v is bool b) __result = b;
            // ULTRAKILL's cheats as the real game left them stay out of Ultracraft (Minecraft's Cheats settings switch them)
            else if (Bridge.AllWeapons && key != null && key.StartsWith("cheat.")) __result = fallback;
        }
    }

    /// <summary>ULTRAKILL saves its cheats in its settings files (cheat.*); while it runs for Ultracraft they're never
    /// written there, nor cleared (the real game's own choices stay as they were).</summary>
    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.SetBool))]
    static class CheatsNotSaved
    {
        static bool Prefix(string key) => !(Bridge.AllWeapons && key != null && key.StartsWith("cheat."));
    }

    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.DeleteKey))]
    static class CheatsNotCleared
    {
        static bool Prefix(string key) => !(Bridge.AllWeapons && key != null && key.StartsWith("cheat."));
    }

    [HarmonyPatch(typeof(PrefsManager), nameof(PrefsManager.GetBoolLocal))]
    static class PrefBoolLocal
    {
        static void Postfix(string key, ref bool __result)
        {
            if (!Bridge.ReadingStoredPrefs && Bridge.PrefOverrides.TryGetValue(key, out var v) && v is bool b) __result = b;
        }
    }

    /// <summary>Impact frames as long as the Impact Frames setting says (0.1x to 3x).</summary>
    [HarmonyPatch(typeof(TimeController), nameof(TimeController.HitStop))]
    static class HitStopLength
    {
        static void Prefix(ref float length) => length *= Bridge.ImpactScale;
    }

    [HarmonyPatch(typeof(TimeController), nameof(TimeController.TrueStop))]
    static class TrueStopLength
    {
        static void Prefix(ref float length) => length *= Bridge.ImpactScale;
    }
}
