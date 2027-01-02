package gg.calvos.craft.juego;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.AtlasIds;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.resources.Identifier;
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
	 * @param nombre el suyo, que cambia si él lo cambia @param piel su aspecto de entonces, o null: así su cara sale aunque no esté conectado
	 * @param valor en monedas, para ordenarlos @param objeto su clave, o null si el premio son monedas @param premio cómo se lee
	 */
	public record Ganado(UUID quien, String nombre, String piel, String juego, int valor, String objeto, int cuantos, String premio, long cuando) {
		/** El premio, para un sitio de esa anchura en puntos: «Un bloque de netherita» queda en «Bloque de netherita». */
		public String corto(int puntos) {
			String t = this.cuantos == 1 && CORTOS.containsKey(this.objeto) ? CORTOS.get(this.objeto) : this.premio.replaceFirst("^(Unos|Unas|Una|Un) ", "");
			t = t.substring(0, 1).toUpperCase(Locale.ROOT) + t.substring(1);
			if (ancho(t) <= puntos) {
				return t;
			}
			while (ancho(t + "...") > puntos) {
				t = t.substring(0, t.length() - 1);
			}
			return t.stripTrailing() + "...";
		}

		/** Lo que ocupa en la letra de Minecraft. */
		private static int ancho(String t) {
			return t.chars().map(c -> "i!.,:;|'í".indexOf(c) >= 0 ? 2 : c == 'l' ? 3 : " tI[]\"".indexOf(c) >= 0 ? 4 : "fk()<>*{}".indexOf(c) >= 0 ? 5 : c == '¤' ? 10 : 6).sum();
		}

		/** Su cara, como una letra más de un texto. */
		public Component cara() {
			PropertyMap piel = this.piel == null ? PropertyMap.EMPTY : new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", this.piel)));
			return Component.object(new PlayerSprite(ResolvableProfile.createResolved(new GameProfile(this.quien, this.nombre, piel)), true), Component.empty());
		}
	}

	/** Los objetos con un nombre demasiado largo para las pantallas. */
	private static final Map<String, String> CORTOS = Map.of("minecraft:totem_of_undying", "Tótem de inmortalidad", "minecraft:enchanted_golden_apple", "Manzana encantada");

	/** Un premio que puede tocar, para los puestos libres de la pantalla. @param dibujo un objeto de Minecraft */
	public record PorGanar(String juego, String dibujo, String premio) {
		public Component icono() {
			return Component.object(new AtlasSprite(AtlasIds.ITEMS, Identifier.withDefaultNamespace("item/" + this.dibujo)), Component.empty());
		}
	}

	/** De más a menos valor: salen los primeros que quepan. */
	public static final List<PorGanar> POR_GANAR = List.of(
		new PorGanar("La Veta", "diamond", "¤" + Veta.mayor()), new PorGanar("Megaloot", "gold_ingot", "¤" + Megaloot.NIVELES.getLast().monedas()), new PorGanar("Megaloot", "elytra", "Élitros"),
		new PorGanar("Tragaperras", "bell", "El bote"), new PorGanar("El Cohete", "firework_rocket", "¤" + Cohete.mayor())
	);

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
		Guardado.apuntar(archivo, () -> GSON.toJson(datos));
		return g;
	}

	static void renombrar(UUID quien, String nombre) {
		boolean sale = false;
		for (List<Ganado> l : List.of(datos.mejores, datos.ultimos)) {
			for (int i = 0; i < l.size(); i++) {
				Ganado g = l.get(i);
				if (g.quien.equals(quien)) {
					l.set(i, new Ganado(quien, nombre, g.piel, g.juego, g.valor, g.objeto, g.cuantos, g.premio, g.cuando));
					sale = true;
				}
			}
		}
		if (sale) {
			version++;
			Guardado.apuntar(archivo, () -> GSON.toJson(datos));
		}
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

	/** Cambia con cada premio nuevo, o si un ganador cambia de nombre: la pantalla solo se rehace entonces. */
	public static int version() {
		return version;
	}
}
