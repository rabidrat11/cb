package rabidrat.cb;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;

/** The mod's id, log and folder. */
public final class Cb {
    private Cb() {}

    public static final String MOD_ID = "cb";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    /** Everything cb saves is in here: {@code config/cb}. */
    public static final Path FOLDER = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
