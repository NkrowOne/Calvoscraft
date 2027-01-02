package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** La skin de cada jugador, también la de quien no está en línea: la que llevaba al salir o, si no ha vuelto desde que se apunta, la que le guarda SkinRestorer. */
final class Pieles {
	/**
	 * @param textura su nombre en el servidor de Minecraft, o vacío si lleva la de serie
	 * @param fina si es la de brazos estrechos
	 */
	record Piel(String textura, boolean fina) {
	}

	private static final Piel DE_SERIE = new Piel("", false);
	private static final Pattern TEXTURA = Pattern.compile("https?://textures\\.minecraft\\.net/texture/([0-9a-f]{32,64})");
	/** Lo que se ha leído ya de los archivos de SkinRestorer. */
	private static final Map<UUID, Piel> LEIDAS = new HashMap<>();

	private Pieles() {
	}

	static Piel de(UUID id) {
		ServerPlayer j = Amistades.conectado(id);
		if (j != null) {
			return puesta(j);
		}
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.piel != null ? new Piel(c.piel, c.pielFina) : LEIDAS.computeIfAbsent(id, Pieles::guardada);
	}

	/** La que lleva quien está en línea. */
	static Piel puesta(ServerPlayer j) {
		return j.getGameProfile().properties().get("textures").stream().findFirst().map(t -> leer(t.value())).orElse(DE_SERIE);
	}

	private static Piel guardada(UUID id) {
		Path ficha = CalvosCraft.servidor().getWorldPath(LevelResource.ROOT).resolve("skinrestorer/" + id + ".json");
		try {
			JsonObject o = Files.isRegularFile(ficha) ? JsonParser.parseString(Files.readString(ficha)).getAsJsonObject() : null;
			return o == null || !o.has("value") || !o.get("value").isJsonObject() ? DE_SERIE : leer(o.getAsJsonObject("value").get("value").getAsString());
		} catch (Exception e) {
			CalvosCraft.LOG.warn("No se ha podido leer la skin guardada de {}", id, e);
			return DE_SERIE;
		}
	}

	/** @param valor la ficha de la skin, tal como va en el perfil del jugador */
	private static Piel leer(String valor) {
		try {
			JsonObject o = JsonParser.parseString(new String(Base64.getDecoder().decode(valor), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
			Matcher m = TEXTURA.matcher(o == null ? "" : o.get("url").getAsString());
			return m.matches() ? new Piel(m.group(1), o.has("metadata") && o.getAsJsonObject("metadata").has("model") && o.getAsJsonObject("metadata").get("model").getAsString().equals("slim")) : DE_SERIE;
		} catch (RuntimeException e) { // La escribe el perfil del jugador.
			return DE_SERIE;
		}
	}
}
