package gg.calvos.craft.red;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.juego.Horma;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.geyser.session.auth.BedrockClientData;

/** La skin tal como la manda el juego de Bedrock al entrar. */
final class PielGeyser {
	/** Con qué nombre busca el modelo cada imagen de más, según su clase. */
	private static final String[] PARTES = {"", Horma.ROSTRO, "animated_32x32", "animated_128x128"};

	/** Lo que ha mandado cada uno, hasta que se hace su skin. Geyser lo olvida antes de que el jugador esté en el mundo. */
	private static final Map<GeyserSession, String> ENVIADO = Collections.synchronizedMap(new WeakHashMap<>());

	private PielGeyser() {
	}

	static void llega(GeyserSession s) {
		BedrockClientData d = s.getClientData();
		if (d != null && d.isPersonaSkin() && d.getOriginalString() != null) {
			ENVIADO.put(s, d.getOriginalString());
		}
	}

	static Horma.Original de(GeyserSession s) {
		BedrockClientData d = s.getClientData();
		String enviado = ENVIADO.remove(s);
		return d == null || d.getSkinData() == null ? null : new Horma.Original(
			d.getSkinData(), d.getSkinImageWidth(), d.getSkinImageHeight(), texto(d.getGeometryName()), texto(d.getGeometryData()), "slim".equalsIgnoreCase(d.getArmSize()), caras(enviado)
		);
	}

	private static String texto(byte[] t) {
		return t == null ? "" : new String(t, StandardCharsets.UTF_8);
	}

	/** El rostro de los personajes del creador va aparte, porque parpadea. Geyser no lo lee: hay que buscarlo en lo que ha mandado el juego. */
	private static List<Horma.Cara> caras(String enviado) {
		List<Horma.Cara> l = new ArrayList<>();
		String[] trozos = enviado == null ? new String[0] : enviado.split("\\.");
		if (trozos.length == 3 && JsonParser.parseString(new String(Base64.getUrlDecoder().decode(trozos[1]), StandardCharsets.UTF_8)) instanceof JsonObject o && o.has("AnimatedImageData")) {
			for (JsonElement e : o.getAsJsonArray("AnimatedImageData")) {
				JsonObject i = e.getAsJsonObject();
				int clase = i.get("Type").getAsInt();
				if (clase > 0 && clase < PARTES.length && l.size() < PARTES.length) {
					l.add(new Horma.Cara(PARTES[clase], Base64.getDecoder().decode(i.get("Image").getAsString()), i.get("ImageWidth").getAsInt(), i.get("ImageHeight").getAsInt()));
				}
			}
		}
		return l;
	}
}
