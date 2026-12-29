package rabidrat.cb.remap;

import rabidrat.cb.settings.Feature;
import rabidrat.cb.settings.Toggle;

/** The settings of {@link GlobalRemap}; the remaps themselves are kept in {@link RemapProfiles}. */
public final class BlockRemapsSettings extends Feature {
    public static final BlockRemapsSettings INSTANCE = new BlockRemapsSettings();

    /** A remapped stair, slab, fence, wall or end portal (or its frame) keeps its shape when its target is a plain block. */
    public final Toggle keepShape = add(new Toggle("keep_shape", "Keep block shape",
        "Remapped stairs, slabs, fences and walls keep their shape", false));

    private BlockRemapsSettings() {
        super("block_remaps", "Remaps");
        keepShape.onChange(GlobalRemap::rebuild);
    }

    @Override
    protected void onToggle(boolean on) {
        GlobalRemap.rebuild();
    }
}
