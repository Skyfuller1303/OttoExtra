package de.ottoextra.horses;

import com.google.gson.Gson;
import de.ottoextra.api.OttoExtraApiClient;
import de.ottoextra.api.model.AnimalBreedingFarm;
import de.ottoextra.api.model.AnimalBreedingHorse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

/** Renaming and farm assignment from the stored record, without a live animal observation. */
class HorseRegistryRecordEditTest {
    private static final UUID HORSE = UUID.randomUUID();
    private static final AnimalBreedingFarm FARM =
            new AnimalBreedingFarm("apfelhof", "Apfelhof", 0, "", false, "editor", false);
    private static final AnimalBreedingFarm READ_ONLY =
            new AnimalBreedingFarm("lesehof", "Lesehof", 0, "", false, "viewer", false);

    @AfterEach void reset() { HorseRegistry.shutdown(); }

    @Test void recordIsRenamedWithoutObservation() {
        AnimalBreedingHorse original = horse(true, "Alrik");
        initialize((method, args) -> switch (method) {
            case "animalBreedingRole" -> done(Optional.of("editor"));
            case "animalBreedingHorses" -> done(List.of(original));
            case "putAnimalBreedingHorseName" -> {
                var draft = (AnimalBreedingHorse) args[0];
                assertEquals("Berta", draft.registryName());
                assertEquals("Alt", draft.currentFarm());
                assertEquals("Nord", draft.origin());
                assertEquals("14", draft.speed());
                assertEquals(original.updatedAtEpochMillis() + 1, draft.updatedAtEpochMillis());
                yield done(horse(true, "Berta"));
            }
            default -> throw new AssertionError(method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        assertTrue(HorseRegistry.observation(HORSE).isEmpty());
        assertTrue(HorseRegistry.canEditName(HORSE, null));
        HorseRegistry.saveName(HORSE, "  Berta ", null).join();
        assertEquals("Berta", HorseRegistry.name(HORSE).orElseThrow());
        assertEquals("Berta", HorseRegistry.databaseRecord(HORSE).orElseThrow().registryName());
        assertTrue(HorseRegistry.canEditName(HORSE, null));
    }

    @Test void recordWithoutEditRightCannotBeRenamed() {
        initialize((method, args) -> switch (method) {
            case "animalBreedingRole" -> done(Optional.of("viewer"));
            case "animalBreedingHorses" -> done(List.of(horse(false, "Alrik")));
            default -> throw new AssertionError("Unexpected write " + method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        assertFalse(HorseRegistry.canEditName(HORSE, null));
        assertEquals(HorseRegistry.FarmProblem.Reason.NO_ANIMAL_RIGHT, reason(HorseRegistry.saveName(HORSE, "Neu", null)));
    }

    @Test void unknownRecordWithoutObservationCannotBeRenamed() {
        initialize((method, args) -> { throw new AssertionError(method); });
        assertThrows(CompletionException.class, () -> HorseRegistry.saveName(HORSE, "Neu", null).join());
    }

    @Test void recordsAndPermissionsStayDuringRefresh() {
        var reply = new CompletableFuture<List<AnimalBreedingHorse>>();
        int[] calls = {0};
        initialize((method, args) -> switch (method) {
            case "animalBreedingRole" -> done(Optional.of("editor"));
            case "animalBreedingHorses" -> calls[0]++ == 0 ? done(List.of(horse(true, "Alrik"))) : reply;
            default -> throw new AssertionError(method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        var refresh = HorseRegistry.refreshDatabaseRecords();
        assertEquals(1, HorseRegistry.databaseRecords().size());
        assertTrue(HorseRegistry.canEditName(HORSE, null));
        assertFalse(HorseRegistry.databaseLoaded());
        reply.completeExceptionally(new IllegalStateException("Offline"));
        assertTrue(refresh.isCompletedExceptionally());
        assertEquals(1, HorseRegistry.databaseRecords().size());
        assertTrue(HorseRegistry.canEditName(HORSE, null));
    }

    @Test void successfulRefreshReplacesRecords() {
        int[] calls = {0};
        initialize((method, args) -> switch (method) {
            case "animalBreedingRole" -> done(Optional.of("editor"));
            case "animalBreedingHorses" -> done(calls[0]++ == 0 ? List.of(horse(true, "Alrik")) : List.<AnimalBreedingHorse>of());
            default -> throw new AssertionError(method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        HorseRegistry.refreshDatabaseRecords().join();
        assertTrue(HorseRegistry.databaseRecords().isEmpty());
    }

    @Test void farmListStateTracksLoadingAndFailure() {
        var reply = new CompletableFuture<List<AnimalBreedingFarm>>();
        initialize((method, args) -> reply);
        assertEquals(HorseRegistry.FarmsState.NOT_LOADED, HorseRegistry.farmsState());
        HorseRegistry.refreshFarms();
        assertEquals(HorseRegistry.FarmsState.LOADING, HorseRegistry.farmsState());
        reply.complete(List.of(FARM));
        assertEquals(HorseRegistry.FarmsState.LOADED, HorseRegistry.farmsState());
        assertEquals(List.of(FARM), HorseRegistry.farms());
    }

    @Test void assignFarmReportsConcreteReasons() {
        var farms = new CompletableFuture<List<AnimalBreedingFarm>>();
        initialize((method, args) -> switch (method) {
            case "animalBreedingFarms" -> farms;
            case "animalBreedingRole" -> done(Optional.of("editor"));
            case "animalBreedingHorses" -> done(List.of(horse(true, "Alrik")));
            default -> throw new AssertionError("Unexpected write " + method);
        });
        assertEquals(HorseRegistry.FarmProblem.Reason.RECORD_MISSING, reason(HorseRegistry.assignFarm(HORSE, "apfelhof", null)));
        HorseRegistry.refreshDatabaseRecords().join();
        HorseRegistry.refreshFarms();
        assertEquals(HorseRegistry.FarmProblem.Reason.FARMS_LOADING, reason(HorseRegistry.assignFarm(HORSE, "apfelhof", null)));
        farms.complete(List.of(FARM, READ_ONLY));
        assertEquals(HorseRegistry.FarmProblem.Reason.FARM_NOT_FOUND, reason(HorseRegistry.assignFarm(HORSE, "fehlt", null)));
        assertEquals(HorseRegistry.FarmProblem.Reason.NO_FARM_RIGHT, reason(HorseRegistry.assignFarm(HORSE, "lesehof", null)));
    }

    @Test void assignFarmReportsFailedFarmLoad() {
        initialize((method, args) -> switch (method) {
            case "animalBreedingFarms" -> CompletableFuture.failedFuture(new IllegalStateException("Offline"));
            case "animalBreedingRole" -> done(Optional.of("editor"));
            case "animalBreedingHorses" -> done(List.of(horse(true, "Alrik")));
            default -> throw new AssertionError(method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        assertThrows(CompletionException.class, () -> HorseRegistry.refreshFarms().join());
        assertEquals(HorseRegistry.FarmProblem.Reason.FARMS_FAILED, reason(HorseRegistry.assignFarm(HORSE, "apfelhof", null)));
    }

    @Test void assignFarmReportsMissingAnimalRight() {
        initialize((method, args) -> switch (method) {
            case "animalBreedingFarms" -> done(List.of(FARM));
            case "animalBreedingRole" -> done(Optional.of("viewer"));
            case "animalBreedingHorses" -> done(List.of(horse(false, "Alrik")));
            default -> throw new AssertionError(method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        HorseRegistry.refreshFarms().join();
        assertEquals(HorseRegistry.FarmProblem.Reason.NO_ANIMAL_RIGHT, reason(HorseRegistry.assignFarm(HORSE, "apfelhof", null)));
    }

    @Test void renameAndFarmAreBothApplied() {
        var stored = new AnimalBreedingHorse[] {horse(true, "Alrik")};
        initialize((method, args) -> switch (method) {
            case "animalBreedingFarms" -> done(List.of(FARM));
            case "animalBreedingRole" -> done(Optional.of("editor"));
            case "animalBreedingHorses" -> done(List.of(stored[0]));
            case "putAnimalBreedingHorseName" -> {
                var draft = (AnimalBreedingHorse) args[0];
                stored[0] = withFarm(draft, "Alt", 2);
                yield done(stored[0]);
            }
            case "putAnimalBreedingHorse" -> {
                var draft = (AnimalBreedingHorse) args[0];
                assertEquals("Berta", draft.registryName());
                stored[0] = withFarm(draft, draft.currentFarm(), 3);
                yield done(stored[0]);
            }
            default -> throw new AssertionError(method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        HorseRegistry.refreshFarms().join();
        var saved = HorseRegistry.saveNameAndFarm(HORSE, "Berta", null, "", "", "apfelhof").join();
        assertEquals("Apfelhof", saved.currentFarm());
        assertEquals("Berta", HorseRegistry.databaseRecord(HORSE).orElseThrow().registryName());
        assertEquals("Apfelhof", HorseRegistry.databaseRecord(HORSE).orElseThrow().currentFarm());
    }

    @Test void failedFarmStepAfterRenameIsReportedAsPartialSave() {
        initialize((method, args) -> switch (method) {
            case "animalBreedingFarms" -> done(List.of(FARM));
            case "animalBreedingRole" -> done(Optional.of("editor"));
            case "animalBreedingHorses" -> done(List.of(horse(true, "Alrik")));
            case "putAnimalBreedingHorseName" -> done(horse(true, "Berta"));
            case "putAnimalBreedingHorse" -> CompletableFuture.failedFuture(new IllegalStateException("Konflikt"));
            default -> throw new AssertionError(method);
        });
        HorseRegistry.refreshDatabaseRecords().join();
        HorseRegistry.refreshFarms().join();
        var error = assertThrows(CompletionException.class,
                () -> HorseRegistry.saveNameAndFarm(HORSE, "Berta", null, "", "", "apfelhof").join());
        assertInstanceOf(HorseRegistry.FarmAssignmentException.class, error.getCause());
        assertEquals("Berta", HorseRegistry.name(HORSE).orElseThrow());
    }

    private static HorseRegistry.FarmProblem.Reason reason(CompletableFuture<?> future) {
        var error = assertThrows(Exception.class, future::join);
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        return assertInstanceOf(HorseRegistry.FarmProblem.class, cause).reason();
    }

    private static <T> CompletableFuture<T> done(T value) {
        return CompletableFuture.completedFuture(value);
    }

    private static AnimalBreedingHorse withFarm(AnimalBreedingHorse base, String farm, long revision) {
        return new Gson().fromJson("{\"entityUuid\":\"" + HORSE + "\",\"registryName\":\"" + base.registryName()
                + "\",\"currentFarm\":\"" + farm + "\",\"canEdit\":true,\"revision\":" + revision + "}",
                AnimalBreedingHorse.class);
    }

    private static AnimalBreedingHorse horse(boolean editable, String name) {
        return new Gson().fromJson("{\"entityUuid\":\"" + HORSE + "\",\"registryName\":\"" + name + "\","
                + "\"origin\":\"Nord\",\"currentFarm\":\"Alt\",\"canEdit\":" + editable
                + ",\"speed\":\"14\",\"jumpHeight\":\"2\",\"updatedAtEpochMillis\":2000,\"observedAtEpochMillis\":1000"
                + ",\"revision\":1}", AnimalBreedingHorse.class);
    }

    private static void initialize(BiFunction<String, Object[], Object> call) {
        var api = (OttoExtraApiClient) Proxy.newProxyInstance(OttoExtraApiClient.class.getClassLoader(),
                new Class<?>[]{OttoExtraApiClient.class}, (proxy, method, args) -> call.apply(method.getName(), args));
        HorseRegistry.initialize(api, () -> true, true);
    }
}
