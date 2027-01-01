package gg.calvos.craft.cliente;

import com.google.gson.JsonObject;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.LlaveAmigosPayload;
import java.io.IOException;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;

/** Deja al launcher la llave con la que enseña los amigos de esta cuenta. El launcher la guarda cifrada y borra el archivo. */
final class LlaveAmigos {
	private LlaveAmigos() {
	}

	/** @param archivo dónde la busca el launcher, o null si no se ha abierto con él */
	static void registrar(Path archivo) {
		PayloadTypeRegistry.clientboundPlay().register(LlaveAmigosPayload.TYPE, LlaveAmigosPayload.STREAM_CODEC);
		ClientPlayNetworking.registerGlobalReceiver(LlaveAmigosPayload.TYPE, (p, contexto) -> {
			// Otro servidor podría enviar una suya, y el launcher dejaría de enseñar los amigos.
			if (archivo != null && CalvosCraftCliente.oficial(contexto.client().getCurrentServer())) {
				guardar(archivo, contexto.client(), p.llave());
			}
		});
	}

	private static void guardar(Path archivo, Minecraft mc, String llave) {
		if (mc.getConnection() == null) {
			return;
		}
		JsonObject o = new JsonObject();
		o.addProperty("account", mc.getConnection().getLocalGameProfile().id().toString());
		o.addProperty("name", mc.getConnection().getLocalGameProfile().name());
		o.addProperty("key", llave);
		try {
			Archivos.escribir(archivo, o.toString());
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se ha podido dejar al launcher la llave de los amigos", e);
		}
	}
}
