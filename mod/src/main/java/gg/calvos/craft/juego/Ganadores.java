package gg.calvos.craft.juego;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.storage.LevelResource;

/** Los premios grandes que ha repartido el Casino: los mejores, uno por jugador, y los últimos. Salen en las pantallas de la entrada: {@link gg.calvos.craft.ciudad.SalaCasino}. */
public final class Ganadores {
	/** Lo que tiene que valer un premio, en monedas, para salir en la pantalla. */
	public static final int GRANDE = 300;
	/** Los que caben en cada pantalla. */
	public static final int CABEN = 5;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/**
	 * @param nombre el que tenía al ganar @param piel su aspecto de entonces, o null: así su cara sale aunque no esté conectado
	 * @param valor en monedas, para ordenarlos @param objeto su clave, o null si el premio son monedas @param premio cómo se lee
	 */
	public record Ganado(UUID quien, String nombre, String piel, String juego, int valor, String objeto, int cuantos, String premio, long cuando) {
		/** Su cara, como una letra más de un texto. */
		public Component cara() {
			PropertyMap piel = this.piel == null ? PropertyMap.EMPTY : new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", this.piel)));
			return Component.object(new PlayerSprite(ResolvableProfile.createResolved(new GameProfile(this.quien, this.nombre, piel)), true), Component.empty());
		}
	}

	private static final class Datos {
		List<Ganado> mejores = new ArrayList<>();
		List<Ganado> ultimos = new ArrayList<>();
	}

	private static Datos datos = new Datos();
	private static Path archivo;
	private static int version;

	private Ganadores() {
	}

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/casino.json");
		datos = new Datos();
		version++;
		if (!Files.exists(archivo)) {
			return;
		}
		try (Reader r = Files.newBufferedReader(archivo)) {
			Datos leidos = GSON.fromJson(r, Datos.class);
			if (leidos != null && leidos.mejores != null && leidos.ultimos != null) {
				datos = leidos;
			}
		} catch (IOException | RuntimeException e) {
			CalvosCraft.LOG.warn("No se pueden leer los premios del Casino; la pantalla empieza vacía", e);
		}
	}

	/** Apunta un premio. @param objeto null si son monedas @param valor lo que vale en monedas @return lo apuntado, o null si no es de los grandes */
	static Ganado anotar(UUID quien, String juego, Item objeto, int cuantos, String premio, int valor) {
		if (valor < GRANDE) {
			return null;
		}
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
		String piel = j == null ? null : j.getGameProfile().properties().get("textures").stream().findFirst().map(Property::value).orElse(null);
		Ganado g = new Ganado(quien, Parcelas.nombre(quien), piel, juego, valor, objeto == null ? null : BuiltInRegistries.ITEM.getKey(objeto).toString(), cuantos, premio, System.currentTimeMillis());
		datos.ultimos.addFirst(g);
		recortar(datos.ultimos);
		// De cada jugador, solo su mejor premio: así caben más nombres.
		datos.mejores.add(g);
		datos.mejores.sort(Comparator.comparingInt(Ganado::valor).reversed().thenComparingLong(Ganado::cuando));
		Set<UUID> vistos = new HashSet<>();
		datos.mejores.removeIf(q -> !vistos.add(q.quien));
		recortar(datos.mejores);
		version++;
		try {
			Archivos.escribir(archivo, GSON.toJson(datos));
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se han podido guardar los premios del Casino", e);
		}
		return g;
	}

	private static void recortar(List<Ganado> l) {
		while (l.size() > CABEN) {
			l.removeLast();
		}
	}

	public static List<Ganado> mejores() {
		return List.copyOf(datos.mejores);
	}

	public static List<Ganado> ultimos() {
		return List.copyOf(datos.ultimos);
	}

	/** Cambia con cada premio nuevo: la pantalla solo se rehace entonces. */
	public static int version() {
		return version;
	}
}
