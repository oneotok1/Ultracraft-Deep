using HarmonyLib;
using UnityEngine;

namespace UltraBridge
{
    /// <summary>A gun key hands V1 one exact weapon; the first switch away from it puts the shop's own choice back.
    ///
    /// <para>Every way of changing weapon - the number keys, the wheel, last weapon, next variation, the shop - ends in
    /// GunControl.SwitchWeapon, so that is where the temporary version is dropped: the shop's equipment was never
    /// touched (the key only ever wrote a version of its own), so clearing it and rebuilding is all it takes.</para>
    /// </summary>
    [HarmonyPatch(typeof(GunControl), nameof(GunControl.SwitchWeapon))]
    static class GunKeySwitch
    {
        /// <summary>Set while the bridge itself is switching (a gun key), which must not undo its own version.</summary>
        internal static bool Switching;

        static void Prefix()
        {
            if (Switching) return;
            if (Bridge.I == null || !Bridge.I.ClearTempVersions()) return;
            // the version went into the prefab ULTRAKILL builds, so the guns have to be built again to go back
            Bridge.ClearWeaponKinds();
            MonoSingleton<GunSetter>.Instance?.ResetWeapons();
        }
    }

    /// <summary>The same for the paths that skip SwitchWeapon (a forced weapon, a shop handing one over).</summary>
    [HarmonyPatch(typeof(GunControl), nameof(GunControl.ForceWeapon))]
    static class GunKeyForce
    {
        static void Prefix()
        {
            if (GunKeySwitch.Switching) return;
            Bridge.I?.ClearTempVersions();
        }
    }

    /// <summary>ULTRAKILL's GunSetter.ForceWeapon omits the four red variants (rev1, sho2, nai2, rock2), so buying one
    /// at the terminal left V1 empty-handed when stepping away. Hand them over the same way blue and green do.</summary>
    [HarmonyPatch(typeof(GunSetter), nameof(GunSetter.ForceWeapon))]
    static class RedVariantForceWeapon
    {
        static void Postfix(GunSetter __instance, string weaponName)
        {
            if (__instance == null || __instance.gunc == null) return;
            int alt = MonoSingleton<PrefsManager>.Instance.GetInt("weapon." + weaponName) == 2 ? 1 : 0;
            UnityEngine.AddressableAssets.AssetReference[] arr = weaponName == "rev1" ? __instance.revolverTwirl
                : weaponName == "sho2" ? __instance.shotgunRed
                : weaponName == "nai2" ? __instance.nailRed
                : weaponName == "rock2" ? __instance.rocketRed : null;
            if (arr != null && arr.Length > 0)
                __instance.gunc.ForceWeapon(arr[Mathf.Min(alt, arr.Length - 1)].ToAsset());
        }
    }
}
