package io.papermc.paper.datapack;

/**
 * Where a datapack comes from.
 * <p>
 * Mirrors Paper's {@code DatapackSource}; {@link #toString()} gives the
 * source's lowercase name, such as {@code "built_in"}.
 */
public interface DatapackSource {

    DatapackSource DEFAULT = create("default");
    DatapackSource BUILT_IN = create("built_in");
    DatapackSource FEATURE = create("feature");
    DatapackSource WORLD = create("world");
    DatapackSource SERVER = create("server");

    private static DatapackSource create(final String name) {
        return new DatapackSource() {
            @Override
            public String toString() {
                return name;
            }
        };
    }
}
