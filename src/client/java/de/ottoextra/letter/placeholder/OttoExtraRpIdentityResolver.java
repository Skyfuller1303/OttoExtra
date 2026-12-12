package de.ottoextra.letter.placeholder;

import de.ottoextra.rpnames.RpNamesServices;
import de.ottoextra.rpnames.model.LocalRpProfile;
import de.ottoextra.rpnames.model.RpIdentityText;

import java.util.Optional;

public final class OttoExtraRpIdentityResolver implements RpIdentityResolver {

    @Override
    public Optional<String> rpName(String playerName) {
        return profile(playerName).filter(LocalRpProfile::hasRpName)
                .map(p -> RpIdentityText.sanitizeOrNull(p.rpName)).filter(java.util.Objects::nonNull);
    }

    @Override
    public Optional<String> title(String playerName) {
        return profile(playerName).filter(LocalRpProfile::hasTitle)
                .map(p -> RpIdentityText.sanitizeOrNull(p.title)).filter(java.util.Objects::nonNull);
    }

    @Override
    public boolean accountKnown(String playerName) {
        return profile(playerName).isPresent();
    }

    private Optional<LocalRpProfile> profile(String playerName) {
        if (RpNamesServices.store() == null || playerName == null || playerName.isBlank()) {
            return Optional.empty();
        }
        return RpNamesServices.displayProfile(null, playerName.trim());
    }
}
