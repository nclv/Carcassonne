package carcassonne.benchmark;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import carcassonne.model.ai.Difficulty;
import carcassonne.model.ai.RuleBasedAI;

/**
 * Registry of the AI strategies that can be entered into a benchmark. To benchmark a new AI, add one line here.
 */
public final class Contestants {
    private static final Map<String, Contestant> REGISTRY = new LinkedHashMap<>();

    static {
        for (Difficulty difficulty : Difficulty.values()) {
            register(new Contestant(difficulty.name().toLowerCase(Locale.ROOT), (settings, seat, random) -> {
                settings.setDifficulty(difficulty, seat);
                return new RuleBasedAI(settings, random);
            }));
        }
        register(new Contestant("greedy", (settings, _, random) -> new GreedyAI(settings, random)));
        register(new Contestant("random", (settings, _, random) -> new RandomMoveAI(settings, random)));
        register(new Contestant("hard-enclave", (settings, seat, random) -> {
            settings.setDifficulty(Difficulty.HARD, seat);
            return new EnclaveAwareAI(settings, random);
        }));
        register(new Contestant("hard-drop", (settings, seat, random) -> {
            settings.setDifficulty(Difficulty.HARD, seat);
            return new TileDropAI(settings, random);
        }));
        for (LargeMeepleAI.Policy policy : LargeMeepleAI.Policy.values()) {
            register(new Contestant("hard-large-" + policy.name().toLowerCase(Locale.ROOT), (settings, seat, random) -> {
                settings.setDifficulty(Difficulty.HARD, seat);
                return new LargeMeepleAI(settings, random, policy);
            }));
        }
        for (int threshold : new int[] {0, 3, 8, 12}) {
            register(new Contestant("hard-abbey-" + threshold, (settings, seat, random) -> {
                settings.setDifficulty(Difficulty.HARD, seat);
                return new AbbeyThresholdAI(settings, random, threshold);
            }));
        }
        register(new Contestant("hard-odds", (settings, seat, random) -> {
            settings.setDifficulty(Difficulty.HARD, seat);
            return new OddsAI(settings, random);
        }));
        for (double points : new double[] {1, 2, 4}) {
            register(new Contestant("hard-goods-" + (int) points, (settings, seat, random) -> {
                settings.setDifficulty(Difficulty.HARD, seat);
                return new GoodsValueAI(settings, random, points);
            }));
        }
        for (CompanionAI.Policy policy : CompanionAI.Policy.values()) {
            register(new Contestant("hard-companion-" + policy.name().toLowerCase(Locale.ROOT), (settings, seat, random) -> {
                settings.setDifficulty(Difficulty.HARD, seat);
                return new CompanionAI(settings, random, policy);
            }));
        }
        for (int required : new int[] {-6, -3, 0, 3, 9, 12}) {
            register(new Contestant("hard-field-" + (required < 0 ? "neg" + -required : required), (settings, seat, random) -> {
                settings.setDifficulty(Difficulty.HARD, seat);
                return new FieldValueAI(settings, random, required);
            }));
        }
    }

    private Contestants() {
    }

    /**
     * Looks up a contestant by name.
     * @param name is the case-insensitive name.
     * @return the contestant, or empty if the name is unknown.
     */
    public static Optional<Contestant> find(String name) {
        return Optional.ofNullable(REGISTRY.get(name.trim().toLowerCase(Locale.ROOT)));
    }

    /**
     * Looks up a contestant by name.
     * @param name is the case-insensitive name.
     * @return the contestant.
     * @throws IllegalArgumentException if the name is unknown, listing the valid names.
     */
    public static Contestant get(String name) {
        return find(name).orElseThrow(() -> new IllegalArgumentException("Unknown AI '" + name + "', choose from " + names()));
    }

    /**
     * Returns the names of all registered contestants.
     * @return the names in registration order.
     */
    public static List<String> names() {
        return List.copyOf(REGISTRY.keySet());
    }

    private static void register(Contestant contestant) {
        REGISTRY.put(contestant.name(), contestant);
    }
}
