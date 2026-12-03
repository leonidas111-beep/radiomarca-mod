package es.radiomarca;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class RadioMod implements ClientModInitializer {
    private static final String URL_POR_DEFECTO = "https://playerservices.streamtheworld.com/api/livestream-redirect/RADIOMARCA_NACIONAL.mp3";
    private final RadioPlayer radio = new RadioPlayer();

    @Override
    public void onInitializeClient() {
        KeyMapping.Category categoria = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath("radiomarca", "radio"));
        KeyMapping tecla = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.radiomarca.toggle", InputConstants.Type.KEYSYM, InputConstants.KEY_RSHIFT, categoria));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (tecla.consumeClick()) {
                if (client.player == null) return;
                if (radio.isPlaying()) {
                    radio.stop();
                    client.player.sendSystemMessage(Component.literal("Radio apagada"));
                } else {
                    client.player.sendSystemMessage(Component.literal("Conectando con la radio..."));
                    radio.start(leerUrl(), error -> client.execute(() -> {
                        if (client.player != null) {
                            client.player.sendSystemMessage(Component.literal("No se pudo escuchar la radio: " + error));
                        }
                    }));
                }
            }
        });
    }

    /** La URL se puede cambiar en config/radiomarca.txt sin recompilar. */
    private static String leerUrl() {
        Path archivo = FabricLoader.getInstance().getConfigDir().resolve("radiomarca.txt");
        try {
            if (Files.exists(archivo)) {
                String url = Files.readString(archivo).strip();
                if (!url.isEmpty()) return url;
            }
            Files.writeString(archivo, URL_POR_DEFECTO);
        } catch (IOException e) {
            // Si no se puede leer ni escribir, se usa la URL por defecto
        }
        return URL_POR_DEFECTO;
    }
}
