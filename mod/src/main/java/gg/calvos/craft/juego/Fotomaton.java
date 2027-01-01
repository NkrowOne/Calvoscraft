package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.SalaFiestas;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * El fotomatón de la Sala de Fiestas: a la de tres, fotografía a quienes estén delante y da una copia a cada uno. La foto es un mapa, así que se puede colgar en un marco y también se ve en Bedrock.
 * El retrato se compone aquí con la skin de cada uno, que se descarga aparte para no detener el servidor. Todas las copias son el mismo mapa: solo se guarda uno.
 */
final class Fotomaton {
	/** Fotos que puede pedir cada jugador al día: cada una es un archivo que se guarda para siempre. */
	private static final int AL_DIA = 3;
	private static final int CABEN = 4;
	private static final int CUENTA = 60;
	private static final int LADO = 128;
	/** Sus skins se piden a Mojang y no se vuelven a pedir en un rato. */
	private static final int RECUERDA = 40;

	/** Una skin. @param puntos 64 × 64, en ARGB; @param fina si tiene los brazos de tres puntos */
	record Skin(int[] puntos, boolean fina) {
		int en(int x, int y) {
			return this.puntos[y * 64 + x];
		}
	}

	private static final Map<String, Skin> SKINS = new LinkedHashMap<>() {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, Skin> e) {
			return this.size() > RECUERDA;
		}
	};
	/** Cuántas se recuerdan de cada jugador. */
	private static final int GUARDA = 6;

	/** Una foto en la que ha salido, para darle copias (ver {@link Parcelas.Cuenta#susFotos}). El dibujo es el del mapa. */
	static final class Foto {
		int mapa;
		String quienes, fecha;

		private ItemStack objeto() {
			ItemStack foto = new ItemStack(Items.FILLED_MAP);
			foto.set(DataComponents.MAP_ID, new MapId(this.mapa));
			foto.set(DataComponents.ITEM_NAME, Component.literal("Foto en la Sala de Fiestas"));
			foto.set(DataComponents.LORE, new ItemLore(List.of(gris(this.quienes), gris(this.fecha))));
			return foto;
		}
	}

	private static HttpClient http;
	private static UUID quien;
	private static int t;

	private Fotomaton() {
	}

	static void empezar(ServerPlayer j) {
		if (quien != null) {
			Fiesta.encima(j, "&ePonte delante: la foto está a punto de salir");
			return;
		}
		Parcelas.Cuenta c = Parcelas.cuenta(j.getUUID());
		if (c.diaFotos == Economia.hoy() && c.fotos >= AL_DIA) {
			Fiesta.encima(j, "&eYa has hecho " + AL_DIA + " fotos hoy. Mañana podrás hacer más");
			return;
		}
		quien = j.getUUID();
		t = CUENTA;
		Fiesta.encima(j, "&fPonte delante del fotomatón y sonríe");
	}

	/** Los que salen: los más cercanos al objetivo, de izquierda a derecha en la foto. */
	private static List<ServerPlayer> delante() {
		JsonObject f = SalaFiestas.datos().getAsJsonObject("fotomaton");
		double x = f.get("x").getAsDouble(), y = f.get("y").getAsDouble(), z = f.get("z").getAsDouble();
		return CalvosCraft.servidor().overworld().players().stream()
			.filter(j -> Sesion.iniciada(j) && !j.isSpectator() && j.isAlive() && Math.abs(j.getX() - x) < 3 && Math.abs(j.getY() - y) < 1.5 && Math.abs(j.getZ() - z) < 1.6)
			.sorted(Comparator.comparingDouble(j -> j.distanceToSqr(x, y, z))).limit(CABEN)
			// Mira hacia el sur: su izquierda es el este.
			.sorted(Comparator.comparingDouble(j -> -j.getX())).toList();
	}

	static void tick() {
		if (quien == null) {
			return;
		}
		if (t > 0) {
			if (t % 20 == 0) {
				for (ServerPlayer j : delante()) {
					Fiesta.grande(j, "&e&l" + t / 20, "", 16);
					Fiesta.suena(j, SoundEvents.NOTE_BLOCK_HAT.value(), 0.8F, 1.4F);
				}
			}
			t--;
			return;
		}
		UUID paga = quien;
		quien = null;
		List<ServerPlayer> salen = delante();
		if (salen.isEmpty()) {
			return;
		}
		Parcelas.cambiar(paga, c -> {
			c.fotos = c.diaFotos == Economia.hoy() ? c.fotos + 1 : 1;
			c.diaFotos = Economia.hoy();
		});
		JsonObject f = SalaFiestas.datos().getAsJsonObject("fotomaton");
		((ServerLevel) salen.getFirst().level()).sendParticles(ParticleTypes.END_ROD, f.get("x").getAsDouble(), f.get("y").getAsDouble() + 1.5, f.get("z").getAsDouble() - 0.9, 14, 0.4, 0.3, 0.05, 0.06);
		salen.forEach(j -> {
			Fiesta.suena(j, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1, 1.3F);
			Fiesta.encima(j, "&fRevelando la foto…");
			Recorrido.hecho(j, Recorrido.Sello.FIESTA);
		});
		List<String> nombres = salen.stream().map(j -> j.getGameProfile().name()).toList();
		List<UUID> ids = salen.stream().map(ServerPlayer::getUUID).toList();
		List<CompletableFuture<Skin>> skins = salen.stream().map(j -> skin(j.getGameProfile().properties().get("textures").stream().findFirst().map(p -> p.value()).orElse(null), j.getGameProfile().name())).toList();
		CompletableFuture.allOf(skins.toArray(CompletableFuture[]::new))
			.thenApply(x -> enMapa(retrato(skins.stream().map(CompletableFuture::join).toList(), LocalDate.now(Economia.ZONA))))
			.whenCompleteAsync((puntos, fallo) -> {
				if (fallo != null) {
					CalvosCraft.LOG.warn("No se ha podido hacer la foto", fallo);
					return;
				}
				entregar(ids, nombres, puntos);
			}, CalvosCraft.servidor());
	}

	private static void entregar(List<UUID> ids, List<String> nombres, byte[] puntos) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		MapItemSavedData datos = MapItemSavedData.createFresh(0, 0, (byte) 0, false, false, nivel.dimension()).locked();
		datos.colors = puntos;
		datos.setDirty();
		MapId id = nivel.getFreeMapId();
		nivel.setMapData(id, datos);
		LocalDate dia = LocalDate.now(Economia.ZONA);
		Foto nueva = new Foto();
		nueva.mapa = id.id();
		nueva.quienes = String.join(", ", nombres);
		nueva.fecha = dia.getDayOfMonth() + "/" + dia.getMonthValue() + "/" + dia.getYear();
		ItemStack foto = nueva.objeto();
		for (UUID quien : ids) {
			Parcelas.cambiar(quien, c -> {
				c.susFotos.add(nueva);
				if (c.susFotos.size() > GUARDA) {
					c.susFotos.removeFirst();
				}
			});
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(quien);
			if (j != null) {
				Baul.entregar(j, foto.copy());
				Fiesta.encima(j, "&aAquí tienes tu foto&f. Cuélgala en tu parcela con &e/parcela fotos");
			}
		}
	}

	/** /parcela fotos: en la parcela solo se cuelgan cosas en modo creativo, y ahí no entra el inventario de fuera. Por eso se dan copias. */
	static void copias(ServerPlayer j) {
		List<Foto> suyas = Parcelas.cuenta(j.getUUID()).susFotos;
		if (suyas.isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&fAún no tienes fotos. Háztelas en el fotomatón de la Sala de Fiestas. ").append(Texto.boton("&a[Ir a la sala]", "/fiesta", "&7Una flecha te lleva hasta allí")));
			return;
		}
		if (!Obra.activa(j)) {
			Obra.pedirPara(j, "&fTus fotos se cuelgan en el modo creativo de tu parcela.");
			return;
		}
		int dadas = 0;
		for (Foto f : suyas.reversed()) {
			ItemStack foto = f.objeto();
			if (!j.getInventory().hasAnyMatching(i -> ItemStack.isSameItemSameComponents(i, foto)) && j.getInventory().add(foto)) {
				dadas++;
			}
		}
		j.sendSystemMessage(Texto.aviso(
			dadas == 0 ? "&fYa llevas tus fotos en el inventario, o no tienes sitio para ellas."
				: "&fAquí " + (dadas == 1 ? "tienes tu foto" : "tienes tus " + dadas + " últimas fotos") + ". Coloca un marco en la pared y haz clic en él con una foto en la mano."
		));
	}

	private static Component gris(String t) {
		return Texto.de("&7" + t).withStyle(s -> s.withItalic(false));
	}

	// --- Las skins -------------------------------------------------------------------------------------------------

	/** Si no tiene o no llega a tiempo, una sencilla con los colores que salgan de su nombre. */
	private static CompletableFuture<Skin> skin(String textura, String nombre) {
		Skin serie = deSerie(nombre);
		if (textura == null) {
			return CompletableFuture.completedFuture(serie);
		}
		try {
			JsonObject o = JsonParser.parseString(new String(Base64.getDecoder().decode(textura), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
			String sitio = o.get("url").getAsString();
			boolean fina = o.has("metadata") && o.getAsJsonObject("metadata").has("model") && o.getAsJsonObject("metadata").get("model").getAsString().equals("slim");
			URI url = URI.create(sitio.replaceFirst("^http:", "https:"));
			// Lo escribe el perfil del jugador: solo se pide a Mojang.
			if (!"textures.minecraft.net".equals(url.getHost())) {
				return CompletableFuture.completedFuture(serie);
			}
			synchronized (SKINS) {
				if (SKINS.containsKey(sitio)) {
					return CompletableFuture.completedFuture(SKINS.get(sitio));
				}
			}
			if (http == null) {
				http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
			}
			return http.sendAsync(HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofByteArray()).thenApply(r -> {
				Skin s = r.statusCode() == 200 && r.body().length < 100_000 ? leer(r.body(), fina) : null;
				if (s != null) {
					synchronized (SKINS) {
						SKINS.put(sitio, s);
					}
				}
				return s == null ? serie : s;
			}).exceptionally(e -> serie);
		} catch (RuntimeException e) {
			return CompletableFuture.completedFuture(serie);
		}
	}

	static Skin leer(byte[] png, boolean fina) {
		try {
			ImageIO.setUseCache(false);
			BufferedImage i = ImageIO.read(new ByteArrayInputStream(png));
			if (i == null || i.getWidth() != 64 || i.getHeight() != 64 && i.getHeight() != 32) {
				return null;
			}
			int[] p = new int[64 * 64];
			i.getRGB(0, 0, 64, i.getHeight(), p, 0, 64);
			if (i.getHeight() == 32) { // Las antiguas: el brazo izquierdo es el otro, del revés.
				for (int y = 0; y < 12; y++) {
					for (int x = 0; x < 4; x++) {
						p[(52 + y) * 64 + 36 + x] = p[(20 + y) * 64 + 47 - x];
					}
				}
			}
			return new Skin(p, fina);
		} catch (java.io.IOException e) {
			return null;
		}
	}

	static Skin deSerie(String nombre) {
		int n = nombre.hashCode();
		int[] pieles = {0xFFF2CBA8, 0xFFDFA878, 0xFFB57A50, 0xFF7C4E32}, pelos = {0xFF2C1E18, 0xFF5C3A22, 0xFFA8652E, 0xFFD9A94A}, ropas = {0xFF2E8F9E, 0xFFC2544E, 0xFF6A4BA0, 0xFFD09030, 0xFF3F7F4A};
		int piel = pieles[Math.floorMod(n, 4)], pelo = pelos[Math.floorMod(n >> 3, 4)], ropa = ropas[Math.floorMod(n >> 6, 5)];
		int[] p = new int[64 * 64];
		pinta(p, 8, 8, 8, 8, piel);
		pinta(p, 8, 8, 8, 2, pelo);
		pinta(p, 8, 10, 1, 2, pelo);
		pinta(p, 15, 10, 1, 2, pelo);
		for (int x : new int[] {9, 13}) {
			pinta(p, x, 12, 1, 1, 0xFFFFFFFF);
			pinta(p, x + 1, 12, 1, 1, 0xFF3A3A48);
		}
		pinta(p, 10, 14, 4, 1, 0xFF9A4A44);
		pinta(p, 20, 20, 8, 12, ropa);
		for (int x : new int[] {44, 36}) {
			pinta(p, x, x == 44 ? 20 : 52, 4, 12, piel);
			pinta(p, x, x == 44 ? 20 : 52, 4, 5, ropa);
		}
		return new Skin(p, false);
	}

	private static void pinta(int[] p, int x, int y, int w, int h, int c) {
		for (int b = y; b < y + h; b++) {
			for (int a = x; a < x + w; a++) {
				p[b * 64 + a] = c;
			}
		}
	}

	// --- La foto ---------------------------------------------------------------------------------------------------

	private static final int MARCO = 6, ABAJO = 104;
	/** Letras de 3 × 5: lo que hace falta para el nombre de la sala y la fecha. */
	private static final Map<Character, String> LETRAS = Map.ofEntries(
		Map.entry('S', "111100111001111"), Map.entry('A', "010101111101101"), Map.entry('L', "100100100100111"), Map.entry('D', "110101101101110"), Map.entry('E', "111100110100111"),
		Map.entry('F', "111100110100100"), Map.entry('I', "111010010010111"), Map.entry('T', "111010010010010"), Map.entry('0', "111101101101111"), Map.entry('1', "010110010010111"),
		Map.entry('2', "111001111100111"), Map.entry('3', "111001011001111"), Map.entry('4', "101101111001001"), Map.entry('5', "111100111001111"), Map.entry('6', "111100111101111"),
		Map.entry('7', "111001010010010"), Map.entry('8', "111101111101111"), Map.entry('9', "111101111001111"), Map.entry('/', "001001010100100"), Map.entry(' ', "000000000000000")
	);

	/** 128 × 128 puntos, en RGB. */
	static int[] retrato(List<Skin> skins, LocalDate dia) {
		int[] f = new int[LADO * LADO];
		for (int y = 0; y < LADO; y++) {
			for (int x = 0; x < LADO; x++) {
				boolean papel = x < MARCO || x >= LADO - MARCO || y < MARCO || y >= ABAJO;
				f[y * LADO + x] = papel ? 0xF4EEDF : fondo(x, y);
			}
		}
		int n = skins.size(), escala = n == 1 ? 5 : 3;
		int paso = n <= 2 ? 56 : n == 3 ? 36 : 24, ancho = paso * (n - 1) + 16 * escala, x0 = (LADO - ancho) / 2;
		int[] orden = n == 4 ? new int[] {1, 3, 0, 2} : n == 3 ? new int[] {1, 0, 2} : n == 2 ? new int[] {0, 1} : new int[] {0};
		for (int k : orden) {
			// Con tres o cuatro, unos detrás de otros. Los de los lados saludan.
			int atras = n == 4 && k % 2 == 1 ? 15 : n == 3 && k == 1 ? 12 : 0;
			int y = n == 1 ? 38 : ABAJO - 20 * escala + 4 - atras;
			figura(f, skins.get(k), x0 + paso * k, y, escala, n > 1 && k == 0, n == 1 || k == n - 1);
		}
		escribe(f, "SALA DE FIESTAS", 110, 0xB4483E);
		String fecha = (dia.getDayOfMonth() < 10 ? "0" : "") + dia.getDayOfMonth() + "/" + (dia.getMonthValue() < 10 ? "0" : "") + dia.getMonthValue() + "/" + dia.getYear();
		escribe(f, fecha, 118, 0x6A6258);
		return f;
	}

	/** Un telón violeta con pliegues y destellos de la bola de espejos. */
	private static int fondo(int x, int y) {
		double baja = (y - MARCO) / (double) (ABAJO - MARCO), pliegue = 0.86 + 0.14 * Math.sin(x * 0.62);
		double r = (74 + 110 * baja) * pliegue, g = (44 + 28 * baja) * pliegue, b = (118 - 20 * baja) * pliegue;
		int[][] luces = {{24, 22, 7, 0xF0B850}, {100, 18, 9, 0x58C0C8}, {62, 14, 5, 0xF08878}, {112, 52, 5, 0xF0B850}, {14, 56, 6, 0x58C0C8}, {44, 34, 4, 0xF0B850}, {86, 38, 4, 0xF08878}};
		for (int[] l : luces) {
			double d = Math.hypot(x - l[0], y - l[1]) / l[2];
			if (d < 1) {
				double a = d > 0.75 ? 0.62 : 0.42;
				r += ((l[3] >> 16 & 255) - r) * a;
				g += ((l[3] >> 8 & 255) - g) * a;
				b += ((l[3] & 255) - b) * a;
			}
		}
		return (int) r << 16 | (int) g << 8 | (int) b;
	}

	/** De frente, de cintura para arriba. @param izquierdo, derecho qué brazos levanta, vistos en la foto */
	private static void figura(int[] f, Skin s, int x, int y, int e, boolean izquierdo, boolean derecho) {
		int w = s.fina ? 3 : 4;
		brazo(f, s, x + (4 - w) * e, y + 8 * e, e, w, 44, 20, 44, 36, izquierdo);
		brazo(f, s, x + 12 * e, y + 8 * e, e, w, 36, 52, 52, 52, derecho);
		parte(f, s, x + 4 * e, y + 8 * e, e, 20, 20, 8, 12, false, 1);
		parte(f, s, x + 4 * e, y + 8 * e, e, 20, 36, 8, 12, false, 1);
		parte(f, s, x + 4 * e, y, e, 8, 8, 8, 8, false, 1);
		parte(f, s, x + 4 * e, y, e, 40, 8, 8, 8, false, 1);
	}

	private static void brazo(int[] f, Skin s, int x, int y, int e, int w, int u, int v, int u2, int v2, boolean arriba) {
		int desde = arriba ? y - 9 * e : y;
		parte(f, s, x, desde, e, u, v, w, 12, arriba, 0.9);
		parte(f, s, x, desde, e, u2, v2, w, 12, arriba, 0.9);
	}

	private static void parte(int[] f, Skin s, int x, int y, int e, int u, int v, int w, int h, boolean bocaAbajo, double luz) {
		for (int b = 0; b < h * e; b++) {
			for (int a = 0; a < w * e; a++) {
				int px = x + a, py = y + b, c = s.en(u + a / e, v + (bocaAbajo ? h - 1 - b / e : b / e));
				if ((c >>> 24) > 100 && px >= MARCO && px < LADO - MARCO && py >= MARCO && py < ABAJO) {
					f[py * LADO + px] = (int) ((c >> 16 & 255) * luz) << 16 | (int) ((c >> 8 & 255) * luz) << 8 | (int) ((c & 255) * luz);
				}
			}
		}
	}

	private static void escribe(int[] f, String t, int y, int color) {
		int x = (LADO - t.length() * 4 + 1) / 2;
		for (int i = 0; i < t.length(); i++) {
			String l = LETRAS.get(t.charAt(i));
			for (int k = 0; k < 15; k++) {
				if (l.charAt(k) == '1') {
					f[(y + k / 3) * LADO + x + i * 4 + k % 3] = color;
				}
			}
		}
	}

	/** Cada punto, con el color de mapa que más se le parece. */
	static byte[] enMapa(int[] rgb) {
		List<int[]> hay = new ArrayList<>();
		for (int id = 4; id < 62 * 4; id++) {
			int c = MapColor.getColorFromPackedId(id);
			if (c >>> 24 != 0) {
				hay.add(new int[] {id, c >> 16 & 255, c >> 8 & 255, c & 255});
			}
		}
		Map<Integer, Byte> sabidos = new java.util.HashMap<>();
		byte[] m = new byte[rgb.length];
		for (int i = 0; i < rgb.length; i++) {
			m[i] = sabidos.computeIfAbsent(rgb[i] & 0xFFFFFF, c -> {
				int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, mejor = 0;
				double menos = Double.MAX_VALUE;
				for (int[] h : hay) {
					double media = (r + h[1]) / 2.0, dr = r - h[1], dg = g - h[2], db = b - h[3];
					double d = (2 + media / 256) * dr * dr + 4 * dg * dg + (2 + (255 - media) / 256) * db * db;
					if (d < menos) {
						menos = d;
						mejor = h[0];
					}
				}
				return (byte) mejor;
			});
		}
		return m;
	}
}
