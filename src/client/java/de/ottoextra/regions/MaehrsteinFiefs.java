package de.ottoextra.regions;

import de.ottoextra.api.model.RegionRecord;

import java.util.HashSet;
import java.util.function.Function;

/** Shared Mährstein fief hierarchy lookup for map cards and the minimap HUD. */
public final class MaehrsteinFiefs {
    private MaehrsteinFiefs() {}

    public static boolean contains(RegionRecord region, Function<String, RegionRecord> byReference) {
        HashSet<String> seen = new HashSet<>();
        RegionRecord current = region;
        for (int depth = 0; current != null && depth < 16; depth++) {
            if (RegionNameKeys.normalize(displayName(current)).equals(RegionNameKeys.normalize("Mährstein"))) {
                return true;
            }
            String parent = first(current.parent_region_ref(), current.parent_region_id());
            if (parent.isBlank() || !seen.add(RegionNameKeys.normalize(parent))) return false;
            current = byReference.apply(parent);
        }
        return false;
    }

    public static String displayName(RegionRecord region) {
        if (region == null) return "";
        return first(region.name_override(), region.name(), region.original_name());
    }

    /** In inactive Mährstein fiefs, the fief name fills the missing faction HUD field. */
    public static String hudFactionFallback(RegionRecord region,
                                           Function<String, RegionRecord> byReference) {
        return contains(region, byReference) ? displayName(region) : "";
    }

    private static String first(String... values) {
        if (values == null) return "";
        for (String value : values) if (value != null && !value.isBlank() && !"-".equals(value.trim())) return value.trim();
        return "";
    }
}
