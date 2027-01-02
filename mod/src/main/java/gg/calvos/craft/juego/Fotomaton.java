package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.calvos.craft.Bedrock;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * El fotomatón del Party Club Sahur: a la de tres, fotografía a quienes estén delante y da una copia a cada uno. La foto es un mapa, así que se puede colgar en un marco y también se ve en Bedrock.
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
	private static final String MOJANG = "https://textures.minecraft.net/texture/";
	/** Los aspectos de Minecraft para quien no tiene uno propio, en el orden del juego: alex, ari, efe, kai, makena, noor, steve, sunny y zuri, con brazos finos y después con brazos anchos. */
	private static final List<String> DE_MINECRAFT = List.of(
		"46acd06e8483b176e8ea39fc12fe105eb3a2a4970f5100057e9d84d4b60bdfa7",
		"6ac6ca262d67bcfb3dbc924ba8215a18195497c780058a5749de674217721892",
		"fece7017b1bb13926d1158864b283b8b930271f80a90482f174cca6a17e88236",
		"226c617fde5b1ba569aa08bd2cb6fd84c93337532a872b3eb7bf66bdd5b395f8",
		"7cb3ba52ddd5cc82c0b050c3f920f87da36add80165846f479079663805433db",
		"6c160fbd16adbc4bff2409e70180d911002aebcfa811eb6ec3d1040761aea6dd",
		"d5c4ee5ce20aed9e33e866c66caa37178606234b3721084bf01d13320fb2eb3f",
		"b66bc80f002b10371e2fa23de6f230dd5e2f3affc2e15786f65bc9be4c6eb71a",
		"eee522611005acf256dbd152e992c60c0bb7978cb0f3127807700e478ad97664",
		"1abc803022d8300ab7578b189294cce39622d9a404cdc00d3feacfdf45be6981",
		"4c05ab9e07b3505dc3ec11370c3bdce5570ad2fb2b562e9b9dd9cf271f81aa44",
		"daf3d88ccb38f11f74814e92053d92f7728ddb1a7955652a60e30cb27ae6659f",
		"e5cdc3243b2153ab28a159861be643a4fc1e3c17d291cdd3e57a7f370ad676f3",
		"dc0fcfaf2aa040a83dc0de4e56058d1bbb2ea40157501f3e7d15dc245e493095",
		"90e75cd429ba6331cd210b9bd19399527ee3bab467b5a9f61cb8a27b177f6789",
		"31f477eb1a7beee631c2ca64d06f8f68fa93a3386d04452ab27f43acdf1b60cb",
		"a3bd16079f764cd541e072e888fe43885e711f98658323db0f9a6045da91ee7a",
		"f5dddb41dcafef616e959c2817808e0be741c89ffbfed39134a13e75b811863d"
	);

	/** Una skin. @param puntos 64 × 64, en ARGB; @param fina si tiene los brazos de tres puntos */
	record Skin(int[] puntos, boolean fina) {
		int en(int x, int y) {
			return this.puntos[y * 64 + x];
		}
	}

	private static final Map<String, CompletableFuture<Skin>> SKINS = new LinkedHashMap<>() {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, CompletableFuture<Skin>> e) {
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
			foto.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "foto"));
			foto.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.MAP_ID, true));
			foto.set(DataComponents.ITEM_NAME, Component.literal("Foto en el Party Club Sahur"));
			foto.set(DataComponents.LORE, new ItemLore(List.of(gris(this.quienes), gris(this.fecha))));
			return foto;
		}
	}

	/** Cada cuántos tics se mira quién tiene una foto en la mano. */
	private static final int MIRA = 10;
	/** Las fotos que el juego de cada jugador ya tiene, aunque no las lleve. */
	private static final Map<UUID, Set<Integer>> VISTAS = new HashMap<>();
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
		delante().forEach(Fotomaton::skin); // Así llegan antes de disparar.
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

	/** Minecraft solo envía el dibujo de un mapa a quien lo lleva, y con el modpack los demás lo verían en blanco en su mano. Cada foto se envía una vez a cada jugador que la tiene cerca. */
	private static void mostrar(ServerPlayer j, ItemStack foto) {
		MapId id = foto.get(DataComponents.MAP_ID);
		MapItemSavedData m = id == null || !foto.has(DataComponents.ITEM_NAME) ? null : j.level().getMapData(id);
		if (m == null || !m.locked) { // Un mapa de verdad no se enseña: diría dónde está lo suyo.
			return;
		}
		for (ServerPlayer otro : PlayerLookup.tracking(j)) {
			if (!Bedrock.es(otro) && VISTAS.computeIfAbsent(otro.getUUID(), k -> new HashSet<>()).add(id.id())) {
				otro.connection.send(new ClientboundMapItemDataPacket(id, m.scale, m.locked, List.of(), new MapItemSavedData.MapPatch(0, 0, LADO, LADO, m.colors)));
			}
		}
	}

	static void salir(ServerPlayer j) {
		VISTAS.remove(j.getUUID());
	}

	static void tick() {
		if (CalvosCraft.servidor().getTickCount() % MIRA == 0) {
			for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
				for (InteractionHand mano : InteractionHand.values()) {
					if (j.getItemInHand(mano).is(Items.FILLED_MAP)) {
						mostrar(j, j.getItemInHand(mano));
					}
				}
			}
		}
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
		JsonObject f = SalaFiestas.datos().getAsJsonObject("fotomaton");
		((ServerLevel) salen.getFirst().level()).sendParticles(ParticleTypes.END_ROD, f.get("x").getAsDouble(), f.get("y").getAsDouble() + 1.5, f.get("z").getAsDouble() - 0.9, 14, 0.4, 0.3, 0.05, 0.06);
		salen.forEach(j -> {
			Fiesta.suena(j, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1, 1.3F);
			Fiesta.encima(j, "&fRevelando la foto…");
			Recorrido.hecho(j, Recorrido.Sello.FIESTA);
		});
		List<String> nombres = salen.stream().map(j -> j.getGameProfile().name()).toList();
		List<UUID> ids = salen.stream().map(ServerPlayer::getUUID).toList();
		List<CompletableFuture<Skin>> skins = salen.stream().map(Fotomaton::skin).toList();
		CompletableFuture.allOf(skins.toArray(CompletableFuture[]::new))
			.thenApply(x -> enMapa(retrato(skins.stream().map(CompletableFuture::join).toList(), LocalDate.now(Economia.ZONA))))
			.whenCompleteAsync((puntos, fallo) -> {
				if (fallo != null) {
					CalvosCraft.LOG.warn("No se ha podido hacer la foto", fallo);
					for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
						if (ids.contains(j.getUUID())) {
							Fiesta.encima(j, "&eLa foto no ha salido bien y no cuenta. Hazte otra");
						}
					}
					return;
				}
				Parcelas.cambiar(paga, c -> {
					c.fotos = c.diaFotos == Economia.hoy() ? c.fotos + 1 : 1;
					c.diaFotos = Economia.hoy();
				});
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
			j.sendSystemMessage(Texto.aviso("&fAún no tienes fotos. Háztelas en el fotomatón del Party Club Sahur. ").append(Texto.boton("&a[Ver el camino]", "/fiesta", "&7Una flecha te lleva hasta allí")));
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

	/** Las que recuerda, de la más reciente a la más antigua. */
	static List<ItemStack> suyas(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).susFotos.reversed().stream().map(Foto::objeto).toList();
	}

	static boolean suya(ServerPlayer j, ItemStack i) {
		MapId m = i.get(DataComponents.MAP_ID);
		return i.is(Items.FILLED_MAP) && m != null && Parcelas.cuenta(j.getUUID()).susFotos.stream().anyMatch(f -> f.mapa == m.id());
	}

	private static Component gris(String t) {
		return Texto.de("&7" + t).withStyle(s -> s.withItalic(false));
	}

	// --- Las skins -------------------------------------------------------------------------------------------------

	/** La suya o, si no tiene, la que Minecraft le pone según su identificador: es la que ven los demás. */
	static CompletableFuture<Skin> skin(ServerPlayer j) {
		int n = Math.floorMod(j.getUUID().hashCode(), DE_MINECRAFT.size());
		String sitio = MOJANG + DE_MINECRAFT.get(n);
		boolean fina = n < DE_MINECRAFT.size() / 2;
		try {
			for (var p : j.getGameProfile().properties().get("textures")) {
				JsonObject o = JsonParser.parseString(new String(Base64.getDecoder().decode(p.value()), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
				String suya = o == null ? "" : o.get("url").getAsString().replaceFirst("^http:", "https:");
				// Lo escribe el perfil del jugador: solo se pide a Mojang.
				if (suya.startsWith(MOJANG)) {
					sitio = suya;
					fina = o.has("metadata") && o.getAsJsonObject("metadata").has("model") && o.getAsJsonObject("metadata").get("model").getAsString().equals("slim");
				}
			}
		} catch (RuntimeException e) {
			CalvosCraft.LOG.warn("No se entiende la skin de {}", j.getScoreboardName(), e);
		}
		return pedir(sitio, fina);
	}

	private static CompletableFuture<Skin> pedir(String sitio, boolean fina) {
		synchronized (SKINS) {
			CompletableFuture<Skin> ya = SKINS.get(sitio);
			if (ya != null && !ya.isCompletedExceptionally()) {
				return ya;
			}
			if (http == null) {
				http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
			}
			CompletableFuture<Skin> s = bajar(sitio, fina).exceptionallyCompose(e -> bajar(sitio, fina)); // Un segundo intento.
			SKINS.put(sitio, s);
			return s;
		}
	}

	private static CompletableFuture<Skin> bajar(String sitio, boolean fina) {
		return http.sendAsync(HttpRequest.newBuilder(URI.create(sitio)).timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofByteArray()).thenApply(r -> {
			Skin s = r.statusCode() == 200 && r.body().length < 100_000 ? leer(r.body(), fina) : null;
			if (s == null) {
				throw new IllegalStateException("No se ha podido descargar " + sitio + ": " + r.statusCode());
			}
			return s;
		});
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

	// --- La foto ---------------------------------------------------------------------------------------------------

	private static final int MARCO = 6, ABAJO = 104;
	/** Letras de 3 × 5: lo que hace falta para el nombre de la sala y la fecha. */
	private static final Map<Character, String> LETRAS = Map.ofEntries(
		Map.entry('S', "111100111001111"), Map.entry('A', "010101111101101"), Map.entry('L', "100100100100111"), Map.entry('D', "110101101101110"), Map.entry('E', "111100110100111"),
		Map.entry('F', "111100110100100"), Map.entry('I', "111010010010111"), Map.entry('T', "111010010010010"), Map.entry('0', "111101101101111"), Map.entry('1', "010110010010111"),
		Map.entry('2', "111001111100111"), Map.entry('3', "111001011001111"), Map.entry('4', "101101111001001"), Map.entry('5', "111100111001111"), Map.entry('6', "111100111101111"),
		Map.entry('7', "111001010010010"), Map.entry('8', "111101111101111"), Map.entry('9', "111101111001111"), Map.entry('/', "001001010100100"), Map.entry(' ', "000000000000000"),
		Map.entry('B', "110101110101110"), Map.entry('C', "111100100100111"), Map.entry('H', "101101111101101"), Map.entry('P', "111101111100100"), Map.entry('R', "110101110101101"),
		Map.entry('U', "101101101101111"), Map.entry('Y', "101101010010010")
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
		escribe(f, "PARTY CLUB SAHUR", 110, 0xB4483E);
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
			String l = LETRAS.getOrDefault(t.charAt(i), LETRAS.get(' '));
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
		Map<Integer, Byte> sabidos = new HashMap<>();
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
