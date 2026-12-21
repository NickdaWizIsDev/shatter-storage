package dev.shatterdev.shatterstorage;

import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;

import java.util.logging.Level;

public final class ShatterStoragePlugin extends JavaPlugin {

    public ShatterStoragePlugin(JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        this.getCodecRegistry(Interaction.CODEC).register(
                "ShatterOpenStorageHeart",
                OpenStorageHeartInteraction.class,
                OpenStorageHeartInteraction.CODEC
        );
        this.getCommandRegistry().registerCommand(new StorageKitCommand());
        getLogger().at(Level.INFO).log("ShatterStorage loaded — Storage Heart & Storage Connectors ready.");
    }
}
