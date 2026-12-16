package de.ottoextra.regions;

import de.ottoextra.api.model.FactionRecord;
import de.ottoextra.api.model.RegionRecord;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Resolve player affiliations against current holdings, even if a faction still names its old fief. */
public final class CurrentFief {
    private CurrentFief() {}

    static Map<String, RegionRecord> byOwner(List<RegionRecord> regions) {
        var unique = new HashMap<String, RegionRecord>();
        var ambiguous = new HashSet<String>();
        for (RegionRecord region : regions) {
            var owner = region.current_faction();
            if (owner == null || owner.uuid() == null || owner.uuid().isBlank()) continue;
            if (unique.put(owner.uuid(), region) != null) ambiguous.add(owner.uuid());
        }
        ambiguous.forEach(unique::remove);
        return Map.copyOf(unique);
    }

    public static String name(RegionDataService data, FactionRecord faction) {
        if (faction == null) return "";
        if (data != null) {
            RegionRecord region = data.uniqueHolding(faction.uuid());
            if (region == null) {
                region = data.regionByName(faction.region_id()).orElse(null);
                if (region != null && !"local".equals(faction.source())
                        && (region.current_faction() == null || faction.uuid() == null
                        || !faction.uuid().equals(region.current_faction().uuid()))) return "";
            }
            if (region != null) {
                if (present(region.name_override())) return region.name_override();
                if (present(region.name())) return region.name();
            }
        }
        if (present(faction.region_name())) return faction.region_name();
        return present(faction.region_id()) ? faction.region_id() : "";
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank() && !"-".equals(value);
    }
}
