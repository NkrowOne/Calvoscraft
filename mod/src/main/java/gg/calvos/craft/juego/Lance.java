package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Aros;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Caidas;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vida;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.red.PeticionPayload;
import gg.calvos.craft.red.RotuloPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Las pruebas de acción de las misiones: atrapar a un ladrón, espantar a quien viene a llevarse algo, golpear lo que asoma, recoger lo que cae del cielo,
 * torear a un animal y volar entre aros. Además, {@link Acoso} persigue a quien lleva un encargo.
 * Cada jugador tiene la suya, y solo él ve sus animales y sus objetos. Ninguna empieza sola: se habla con un vecino, una tarjeta la explica y empieza al aceptarla; si sale mal, ofrece repetirla.
 * Lo que pide cada una está en los pasos de misiones.json, recados.json y serie.json (ver {@link Misiones.Paso}).
 */
abstract class Lance {
	static final String ETIQUETA = "cc_lance";
	static final Set<String> TIPOS = Set.of("atrapa", "espanta", "golpea", "recoge", "torea", "vuela");
	private static final int SEGUNDO = 20;
	/** Lo que se tarda en empezar, para leer de qué va, y lo que se espera para ofrecerla otra vez. */
	private static final int AVISO = 60, DESCANSO = 2 * SEGUNDO;
	/** La tarjeta que la ofrece y lo que se queda a la vista. */
	private static final String TARJETA = "prueba";
	private static final int A_LA_VISTA = 60 * SEGUNDO;
	private static final String MUERTO = "has muerto";
	/** Lo que puede alejarse de donde se la han propuesto, de donde ha fallado, para repetirla, y quien ya la está jugando. */
	private static final double JUNTO = 12, REPITE = 24, LEJOS = 52;
	private static final int ORO = 0xFFC83C, ROJO = 0xFF3030;

	private static final Map<UUID, Lance> VIVOS = new HashMap<>();

	/** Cómo va la tarjeta de cada uno: para qué paso es, dónde se la han propuesto, desde cuándo puede salir, si ya ha salido y si es para repetir. */
	private static final class Oferta {
		private final Misiones.Paso de;
		private final Vec3 donde;
		private int cuando;
		private boolean vista, repite;

		private Oferta(Misiones.Paso de, Vec3 donde) {
			this.de = de;
			this.donde = donde;
		}

		/** Un encargo con perseguidores empieza donde esté quien lo lleva. */
		private boolean cerca(ServerPlayer j) {
			return this.de.acosan != null || this.donde.distanceTo(j.position()) < (this.repite ? REPITE : JUNTO);
		}
	}

	private static final Map<UUID, Oferta> OFERTAS = new HashMap<>();

	/** A esta distancia de quien la propone se entiende que ha vuelto con él, y a esta otra, que se ha ido. */
	private static final double VUELVE = 5, SE_VA = 8;

	/** La que se ha cancelado sin hacerla: al volver con quien la propone, la tarjeta sale otra vez aunque no se le hable. Se conserva al salir del servidor. */
	private static final class Vuelta {
		private final Misiones.Paso de;
		private boolean fuera;

		private Vuelta(Misiones.Paso de, boolean fuera) {
			this.de = de;
			this.fuera = fuera;
		}
	}

	private static final Map<UUID, Vuelta> VUELTAS = new HashMap<>();

	/** Cómo se llama a cada animal: uno, con su artículo, y varios. */
	private static final Map<String, String[]> NOMBRES = Map.ofEntries(
		nombre("fox", "el zorro", "un zorro", "zorros"), nombre("sheep", "la oveja", "una oveja", "ovejas"), nombre("rabbit", "el conejo", "un conejo", "conejos"), nombre("pig", "el cerdito", "un cerdito", "cerditos"),
		nombre("armadillo", "el armadillo", "un armadillo", "armadillos"), nombre("silverfish", "la lepisma", "una lepisma", "lepismas"), nombre("salmon", "el salmón", "un salmón", "salmones"), nombre("chicken", "la gallina", "una gallina", "gallinas"),
		nombre("goat", "la cabra", "una cabra", "cabras"), nombre("parrot", "el loro", "un loro", "loros"), nombre("slime", "la masa", "una masa", "masas"), nombre("wolf", "el perro", "un perro", "perros"), nombre("bee", "la abeja", "una abeja", "abejas"),
		nombre("creeper", "el creeper", "un creeper", "creepers")
	);

	private static Map.Entry<String, String[]> nombre(String especie, String el, String uno, String varios) {
		return Map.entry(especie, new String[]{el, uno, varios});
	}

	/** Si sus animales tienen nombre y, en la que se recogen cosas, las cosas. */
	static boolean nombrada(Misiones.Paso p) {
		return Stream.of(p.bicho, p.acosan).allMatch(b -> b == null || NOMBRES.containsKey(b)) && (!p.es("recoge") || p.uno != null && p.varios != null && (p.trampa == null || p.malo != null && p.malos != null));
	}

	private static String el(String especie) {
		return NOMBRES.get(especie)[0];
	}

	private static boolean ella(String especie) {
		return el(especie).startsWith("la ");
	}

	private static String uno(String especie) {
		return NOMBRES.get(especie)[1];
	}

	private static String varios(String especie) {
		return NOMBRES.get(especie)[2];
	}

	final ServerPlayer j;
	final UUID id;
	final Misiones.Paso p;
	final ServerLevel nivel;
	final RandomSource azar;
	final List<Bicho> bichos = new ArrayList<>();
	private final List<Entity> cosas = new ArrayList<>();
	private final List<Aros.Aro> aros = new ArrayList<>();
	private final List<Caidas.Marca> marcas = new ArrayList<>();
	Vec3 centro;
	int t, hechos, vidas;
	private boolean acabado, perdidos;

	Lance(ServerPlayer j, Misiones.Paso p, Vec3 centro, int vidas) {
		this.j = j;
		this.id = j.getUUID();
		this.p = p;
		this.nivel = j.level();
		this.azar = j.getRandom();
		this.centro = centro;
		this.vidas = vidas;
	}

	// --- Cuándo empieza y cuándo acaba ------------------------------------------------------------------------

	/** La que está jugando, o null. */
	static Lance de(ServerPlayer j) {
		return VIVOS.get(j.getUUID());
	}

	/** Con quién se habla para empezarla: el vecino que está junto al sitio o, si no se dice, quien encarga la misión. */
	static String quien(ServerPlayer j, Misiones.Paso p) {
		return p.avisa != null ? p.avisa : Misiones.activa(j.getUUID());
	}

	/** Lo que se hace en ella, para quien aún no la ha empezado. En Bedrock, la tarjeta solo enseña la primera frase si no caben las dos. */
	private static String explica(Misiones.Paso p) {
		if (p.acosan != null) {
			return (ella(p.acosan) ? "Las " : "Los ") + varios(p.acosan) + " te perseguirán: golpéal" + (ella(p.acosan) ? "a" : "o") + "s para apartarl" + (ella(p.acosan) ? "a" : "o") + "s. Si te alcanzan tres veces, tendrás que repetir el encargo.";
		}
		return switch (p.tipo) {
			case "atrapa" -> "Persigue " + al(p.bicho) + " y tócal" + (ella(p.bicho) ? "a " : "o ") + p.n + " veces. Cada vez que lo consigas, volverá a escapar.";
			case "espanta" -> "Golpea a l" + (ella(p.bicho) ? "a" : "o") + "s " + varios(p.bicho) + " antes de que lleguen al cuadrado dorado. Hay que espantar " + p.n + " y tienes cuatro intentos.";
			case "golpea" -> p.salta ? "Golpea a " + p.n + " " + varios(p.bicho) + " mientras saltan de la fuente."
				: "Golpea a " + p.n + " " + varios(p.bicho) + " en cuanto asomen del suelo." + (p.trampa != null ? " No golpees a los " + varios(p.trampa) + "." : "");
			case "recoge" -> "Ponte debajo de " + p.n + " " + p.varios + " para coger" + los(p.uno, "").trim() + "." + (p.trampa != null ? " Aléjate de " + (p.malo.startsWith("un") ? los(p.malo, p.malos) : "la " + p.malo) + "." : "");
			case "torea" -> "Esquiva " + al(p.bicho) + " cuando embista. Golpéala cuando se maree. Hay que hacerlo " + p.n + " veces y tienes cuatro intentos.";
			default -> "Pisa el chorro de aire y cruza " + p.n + " aros volando. Si caes, vuelve al chorro: no pierdes los que llevas.";
		};
	}

	/** «una nota», «notas»: «las notas». */
	private static String los(String uno, String varios) {
		return (uno.startsWith("una ") ? "las " : "los ") + varios;
	}

	private static String al(String especie) {
		return ("a " + el(especie)).replace("a el ", "al ");
	}

	/** Ha hablado con quien la propone: se la explica una tarjeta, ahora o en cuanto deje el menú que tenga abierto. */
	static void ofrecer(ServerPlayer j, Misiones.Paso p) {
		olvidar(j);
		OFERTAS.put(j.getUUID(), new Oferta(p, j.position()));
		mirar(j, p);
		Seguimiento.avisar(j);
	}

	/** Cada medio segundo, con una prueba como paso que toca: enseña la tarjeta pendiente y la retira si se aleja. Sin haber hablado con nadie no hay ninguna. */
	static void mirar(ServerPlayer j, Misiones.Paso p) {
		Oferta o = OFERTAS.get(j.getUUID());
		if (VIVOS.containsKey(j.getUUID())) {
			return;
		}
		if (o == null) {
			volver(j, p);
			return;
		}
		if (o.de != p) {
			olvidar(j);
			Seguimiento.avisar(j);
			return;
		}
		boolean puede = puede(j);
		if (!puede || !o.cerca(j)) {
			cancela(j, p, o.repite, puede || !Proteccion.ciudad(j) ? "te has alejado demasiado" : null);
			return;
		}
		if (o.vista && ahora() >= o.cuando + A_LA_VISTA) {
			cancela(j, p, o.repite, "se ha agotado el tiempo para responder");
			return;
		}
		if (o.vista || ahora() < o.cuando || Formularios.ocupado(j) || j.containerMenu != j.inventoryMenu) {
			return;
		}
		o.vista = true;
		o.cuando = ahora();
		String que = explica(p), si = o.repite ? "Repetir" : "Empezar", orden = "misiones empezar";
		suena(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.6F, 1.2F);
		if (!Peticiones.mostrar(j, new PeticionPayload(TARJETA, "vecinos", null, "Misión de " + Misiones.corto(Misiones.activa(j.getUUID())) + (p.segundos > 0 ? " · " + p.segundos + " s" : ""), grito(p).replaceAll("&.", ""), que, si, "Ahora no", A_LA_VISTA, A_LA_VISTA), orden, "misiones luego")) {
			j.sendSystemMessage(Texto.aviso("&b" + p.que + ": &f" + que + " ").append(Texto.boton("&a[" + si + "]", "/" + orden, "&7Empieza la prueba")));
		}
	}

	/** La misión sigue en marcha y la prueba se puede hacer al volver con quien la propone: se le dice en el chat, y la línea de arriba lo señala. @param motivo por qué, o null si salta a la vista */
	private static void cancela(ServerPlayer j, Misiones.Paso p, boolean repite, String motivo) {
		olvidar(j);
		VUELTAS.put(j.getUUID(), new Vuelta(p, false));
		suena(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F, 0.8F);
		j.sendSystemMessage(Texto.aviso("&cPrueba cancelada" + (motivo == null ? ". " : ": " + motivo + ". ") + "&fVuelve con &e" + Misiones.corto(quien(j, p)) + " &fpara " + (repite ? "repetirla." : "hacerla.")));
		Seguimiento.dejar(j); // Estaba con la prueba: arriba se le señala a quien se la propone, no lo que buscara antes.
		Seguimiento.avisar(j);
	}

	/** Se fue sin hacerla y ha vuelto. Quien no se ha movido de al lado tiene que hablarle: si no, la tarjeta saldría sin parar. */
	private static void volver(ServerPlayer j, Misiones.Paso p) {
		Vuelta v = VUELTAS.get(j.getUUID());
		if (v == null) {
			return;
		}
		if (v.de != p) {
			VUELTAS.remove(j.getUUID());
			return;
		}
		Vec3 sitio = Lugares.quien(quien(j, p));
		if (sitio == null || !puede(j)) {
			v.fuera |= sitio != null;
			return;
		}
		double lejos = sitio.distanceTo(j.position());
		v.fuera |= lejos > SE_VA;
		if (v.fuera && lejos < VUELVE) {
			ofrecer(j, p);
		}
	}

	private static String grito(Misiones.Paso p) {
		return p.grito == null ? "&e&l¡Te siguen!" : p.grito;
	}

	static boolean vivo(UUID id) {
		return VIVOS.containsKey(id);
	}

	/** Si tiene que volver con quien le propuso la prueba. */
	static boolean espera(ServerPlayer j) {
		return VUELTAS.containsKey(j.getUUID());
	}

	/** Si tiene la tarjeta sin contestar. */
	static boolean ofrecida(ServerPlayer j) {
		Oferta o = OFERTAS.get(j.getUUID());
		return o != null && o.vista && ahora() < o.cuando + A_LA_VISTA;
	}

	/** Lo que se le ofreciera antes ya no cuenta: la tarjeta puede volver a salir. */
	static void olvidar(ServerPlayer j) {
		OFERTAS.remove(j.getUUID());
		VUELTAS.remove(j.getUUID());
		Peticiones.quitar(j, TARJETA);
	}

	/** Ha dicho que no: la misión sigue donde estaba. */
	static void luego(ServerPlayer j) {
		Oferta o = OFERTAS.get(j.getUUID());
		if (o != null && o.vista) {
			olvidar(j); // Ha dicho que no: pasar al lado no basta para preguntárselo otra vez.
			j.sendSystemMessage(Texto.aviso("&cPrueba cancelada. &fCuando quieras " + (o.repite ? "repetirla" : "hacerla") + ", habla con &e" + Misiones.corto(quien(j, o.de)) + "&f."));
			Seguimiento.avisar(j);
		}
	}

	/** Ha aceptado la tarjeta, o ha usado la orden. */
	static void aceptar(ServerPlayer j) {
		Misiones.Paso p = Misiones.paso(j.getUUID());
		if (VIVOS.containsKey(j.getUUID())) {
			return;
		}
		if (p == null || !p.accion() && (p.acosan == null || !Misiones.parado(j))) {
			j.sendSystemMessage(Texto.de("&fAhora no tienes ninguna prueba pendiente"), true);
			return;
		}
		Oferta o = OFERTAS.get(j.getUUID());
		if (!puede(j) || o == null || o.de != p || !o.cerca(j)) {
			j.sendSystemMessage(Texto.de("&fHabla con " + Misiones.corto(quien(j, p)) + " para empezar"), true);
			Seguimiento.avisar(j);
			return;
		}
		olvidar(j);
		if (p.acosan != null) {
			Misiones.arrancar(j);
			return;
		}
		Lance l = switch (p.tipo) {
			case "atrapa" -> new Atrapa(j, p);
			case "espanta" -> new Espanta(j, p);
			case "golpea" -> new Golpea(j, p);
			case "recoge" -> new Recoge(j, p);
			case "torea" -> new Torea(j, p);
			default -> new Vuela(j, p);
		};
		l.empezar();
	}

	final void empezar() {
		VIVOS.put(this.id, this);
		Parcelas.cuenta(this.id).avance = 0;
		this.titulo(grito(this.p), this.instruccion());
		this.suena(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F, 0.8F);
		Seguimiento.avisar(this.j);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static boolean puede(ServerPlayer j) {
		return j.isAlive() && !j.isSpectator() && Sesion.iniciada(j) && Proteccion.ciudad(j) && !Obra.activa(j) && !Juegos.juega(j);
	}

	static void tick(MinecraftServer s) {
		for (UUID id : List.copyOf(OFERTAS.keySet())) {
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			if (j != null && !j.isAlive()) {
				Oferta o = OFERTAS.get(id);
				cancela(j, o.de, o.repite, MUERTO);
				VUELTAS.get(id).fuera = true;
			}
		}
		for (Lance l : List.copyOf(VIVOS.values())) {
			if (l.j.hasDisconnected() || l.j.isRemoved() || Misiones.paso(l.id) != l.p) {
				l.quitar();
				continue;
			}
			boolean lejos = l.lejos() || l.j.isAlive() && !Proteccion.ciudad(l.j);
			if (lejos || !puede(l.j)) {
				l.corta(lejos ? "te has alejado demasiado" : l.j.isAlive() ? null : MUERTO);
				continue;
			}
			l.t++;
			l.volando();
			if (l.t == AVISO) {
				l.suena(SoundEvents.NOTE_BLOCK_PLING.value(), 0.9F, 1.6F);
			}
			if (l.t >= AVISO) {
				l.tick();
			}
			if (!l.acabado && l.p.segundos > 0 && l.segundos() == 0) {
				l.pierde("Se ha agotado el tiempo.");
			}
		}
	}

	boolean lejos() {
		return this.centro.distanceTo(this.j.position()) > LEJOS;
	}

	/** Lo que queda, o 0 si no hay límite o se ha acabado. */
	int segundos() {
		return this.p.segundos == 0 ? 0 : Math.max(0, (this.p.segundos * SEGUNDO - Math.max(0, this.t - AVISO) + 19) / SEGUNDO);
	}

	/** Un acierto más. */
	final void suma() {
		if (this.acabado) {
			return;
		}
		this.hechos++;
		Parcelas.cuenta(this.id).avance = this.hechos;
		this.suena(SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, Math.min(2, 0.9F + 1.1F * this.hechos / this.p.n));
		this.avisa("&a¡Bien! &fLlevas &e" + this.hechos + " de " + this.p.n);
		if (this.hechos >= this.p.n) {
			this.quitar();
			this.suena(SoundEvents.PLAYER_LEVELUP, 0.6F, 1.5F);
			Misiones.superado(this.j, this.p);
		}
	}

	/** Un acierto menos. @param que lo que ha pasado @param pierde lo que se le quita */
	final void resta(String que, String pierde) {
		boolean tenia = this.hechos > 0;
		this.hechos = Math.max(0, this.hechos - 1);
		Parcelas.cuenta(this.id).avance = this.hechos;
		this.avisa("&c" + que + (tenia ? " &fPierdes " + pierde + ": llevas &e" + this.hechos + " de " + this.p.n : ""));
	}

	/** Un fallo de los que se cuentan. @param que lo que ha pasado */
	final void fallo(String que) {
		this.perdidos = true;
		if (--this.vidas <= 0) {
			this.pierde(que);
			return;
		}
		this.suena(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8F, 0.8F);
		this.avisa("&c" + que + " &f" + (this.vidas == 1 ? "Te queda un intento" : "Te quedan " + this.vidas + " intentos"));
		Seguimiento.avisar(this.j);
	}

	/** No ha fallado: se ha ido, o no puede seguir. */
	void corta(String motivo) {
		this.quitar();
		Parcelas.cuenta(this.id).avance = 0;
		cancela(this.j, this.p, true, motivo);
		VUELTAS.get(this.id).fuera |= !this.j.isAlive();
	}

	void pierde(String motivo) {
		this.quitar();
		Parcelas.cuenta(this.id).avance = 0;
		Oferta o = new Oferta(this.p, this.j.position());
		o.cuando = ahora() + DESCANSO;
		o.repite = true;
		OFERTAS.put(this.id, o);
		this.suena(SoundEvents.NOTE_BLOCK_BASS.value(), 0.8F, 0.6F);
		this.titulo("&c&lPrueba fallida", "&f" + motivo);
		Seguimiento.avisar(this.j);
	}

	void quitar() {
		this.acabado = true;
		VIVOS.remove(this.id, this);
		this.bichos.forEach(this::humo);
		this.bichos.clear();
		this.cosas.forEach(c -> {
			c.discard();
			if (c instanceof Cosa q && q.bulto != null) {
				q.bulto.quitar();
			}
		});
		this.cosas.clear();
		this.aros.forEach(Aros.Aro::quitar);
		this.aros.clear();
		this.marcas.forEach(Caidas.Marca::quitar);
		this.marcas.clear();
	}

	/** Ha salido del servidor: cuando vuelva, la tarjeta le espera junto a quien se la propuso. */
	static void desconecta(UUID id) {
		Vuelta v = VUELTAS.get(id);
		Misiones.Paso p = VIVOS.containsKey(id) ? VIVOS.get(id).p : OFERTAS.containsKey(id) ? OFERTAS.get(id).de : v != null ? v.de : null;
		salir(id);
		if (p != null) {
			VUELTAS.put(id, new Vuelta(p, true));
		}
	}

	static void salir(UUID id) {
		VUELTAS.remove(id);
		Lance l = VIVOS.get(id);
		if (l != null) {
			l.quitar();
		}
		if (OFERTAS.remove(id) != null) {
			ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
			if (j != null) {
				Peticiones.quitar(j, TARJETA);
			}
		}
	}

	// --- Lo que cambia de una a otra --------------------------------------------------------------------------

	abstract void tick();

	/** Lo que hay que hacer, en una línea. */
	abstract String instruccion();

	/** Ha golpeado a uno de sus animales, o le ha hecho clic. */
	abstract void golpe(Bicho b);

	/** Los corazones que le quedan, para la línea de arriba; nada si esta prueba no los gasta. */
	final String corazones() {
		return this.vidas > 1 || this.perdidos ? "  &c" + "♥".repeat(this.vidas) : "";
	}

	/** Hacia dónde apunta la flecha de la línea de arriba, o null. */
	Vec3 rumbo() {
		return null;
	}

	/** El golpe o el clic de alguien en un animal. */
	static void golpe(ServerPlayer j, Entity e) {
		Lance l = VIVOS.get(j.getUUID());
		if (l != null && e instanceof Bicho b && b.fuera == 0 && l.bichos.contains(b)) {
			l.golpe(b);
		}
	}

	// --- Herramientas -----------------------------------------------------------------------------------------

	private static void suena(ServerPlayer j, SoundEvent cual, float fuerza, float tono) {
		Misiones.sonar(j, cual, fuerza, tono);
	}

	final void suena(SoundEvent cual, float fuerza, float tono) {
		suena(this.j, cual, fuerza, tono);
	}

	final void avisa(String texto) {
		this.j.sendSystemMessage(Texto.de(texto), true);
	}

	/** Con el modpack, en el rótulo de los juegos, que no tapa el centro de la pantalla. */
	private void titulo(String titulo, String debajo) {
		if (ServerPlayNetworking.canSend(this.j, RotuloPayload.TYPE)) {
			ServerPlayNetworking.send(this.j, new RotuloPayload("vecinos", Misiones.titulo(this.id), titulo, debajo, 4, 76, 10));
			return;
		}
		this.j.connection.send(new ClientboundSetTitlesAnimationPacket(4, 76, 10));
		this.j.connection.send(new ClientboundSetSubtitleTextPacket(Texto.de(debajo)));
		this.j.connection.send(new ClientboundSetTitleTextPacket(Texto.de(titulo)));
	}

	final void polvo(ParticleOptions que, Vec3 p, int n, double ancho, double alto, double rapidez) {
		this.nivel.sendParticles(this.j, que, true, false, p.x, p.y, p.z, n, ancho, alto, ancho, rapidez);
	}

	final void humo(Entity e) {
		this.polvo(ParticleTypes.POOF, e.position().add(0, e.getBbHeight() / 2, 0), 10, 0.25, 0.25, 0.04);
		e.discard();
	}

	/** Un círculo de puntos en el suelo. */
	final void corro(Vec3 p, double radio, int color, int puntos) {
		DustParticleOptions que = new DustParticleOptions(color, 1.5F);
		for (int i = 0; i < puntos; i++) {
			double a = Math.PI * 2 * i / puntos;
			this.polvo(que, p.add(Math.cos(a) * radio, 0.15, Math.sin(a) * radio), 1, 0, 0, 0);
		}
	}

	/** En el suelo: un cuadrado donde hay que ponerse o lo que hay que proteger y, donde va a caer algo malo, un estallido. Nunca un aro, que parece que haya que atravesarlo (el dueño, 2-1). */
	final Caidas.Marca marca(Vec3 pie, boolean peligro) {
		Caidas.Marca m = Caidas.marca(this.j, pie, peligro);
		this.marcas.add(m);
		return m;
	}

	final void retira(Caidas.Marca m) {
		m.quitar();
		this.marcas.remove(m);
	}

	/** Un aro de verdad, para cruzarlo volando. Sin el modpack en Java, solo queda el polvo. */
	final Aros.Aro aro(Vec3 pie) {
		if (!Aros.ve(this.j)) {
			return null;
		}
		Vec3 va = this.j.position().subtract(pie);
		Aros.Aro a = Aros.poner(this.j, Aros.Pieza.ARO, pie, (float) Math.toDegrees(Math.atan2(-va.x, va.z)));
		a.siguiente();
		this.aros.add(a);
		return a;
	}

	final void retira(Aros.Aro a) {
		if (a != null) {
			a.quitar();
			this.aros.remove(a);
		}
	}

	final Bicho nace(String especie, Vec3 donde) {
		Bicho b = new Bicho(this.nivel, especie, this.id);
		b.snapTo(donde.x, donde.y, donde.z, this.azar.nextFloat() * 360, 0);
		b.desde = this.t;
		this.bichos.add(b);
		Vida.pasajera(this.nivel, b);
		return b;
	}

	final Cosa pone(BlockState bloque, Vec3 donde) {
		return this.pone(new Cosa(this.nivel, bloque, this.id), donde);
	}

	final Cosa pone(Cosa c, Vec3 donde) {
		c.setPos(donde);
		c.setStartPos(c.blockPosition());
		this.cosas.add(c);
		Vida.pasajera(this.nivel, c);
		return c;
	}

	final void retira(Entity c) {
		c.discard();
		this.cosas.remove(c);
	}

	static BlockState bloque(String id) {
		return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id)).defaultBlockState();
	}

	/** Sale volando y desaparece. */
	final void despedir(Bicho b, double fuerza) {
		Vec3 va = b.position().subtract(this.j.position()).multiply(1, 0, 1);
		va = va.lengthSqr() < 0.01 ? this.j.getLookAngle().multiply(1, 0, 1).normalize() : va.normalize();
		b.guiado = false;
		b.setNoGravity(false);
		b.getNavigation().stop();
		b.fuera = this.t + 22;
		b.setDeltaMovement(va.x * fuerza, 0.85, va.z * fuerza);
		this.polvo(ParticleTypes.CRIT, b.position().add(0, b.getBbHeight() / 2, 0), 12, 0.3, 0.3, 0.3);
		this.suena(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.9F, 1);
		this.suena(b.voz("hurt", SoundEvents.PLAYER_ATTACK_STRONG), 0.9F, 1.2F);
	}

	/** Los que han salido volando dan vueltas en el aire y se van. */
	private void volando() {
		this.bichos.removeIf(b -> {
			if (b.isRemoved()) {
				return true;
			}
			if (b.fuera == 0) {
				return false;
			}
			float giro = b.getYRot() + 40;
			b.setYRot(giro);
			b.setYHeadRot(giro);
			if (this.t < b.fuera) {
				return false;
			}
			this.humo(b);
			return true;
		});
	}

	final long vivos() {
		return this.bichos.stream().filter(b -> b.fuera == 0).count();
	}

	/** Le da un empujón a quien juega. En la ciudad no se hace daño al caer. */
	final void empuja(Vec3 va, double fuerza, double sube) {
		Vec3 d = va.multiply(1, 0, 1);
		d = d.lengthSqr() < 0.001 ? Vec3.ZERO : d.normalize().scale(fuerza);
		this.j.setDeltaMovement(d.x, sube, d.z);
		this.j.syncVelocity = true;
	}

	/** Un sitio de la calle al aire libre, entre esas distancias, o null. */
	final Vec3 hueco(Vec3 desde, double cerca, double lejos) {
		for (int i = 0; i < 30; i++) {
			double a = this.azar.nextDouble() * Math.PI * 2, r = cerca + this.azar.nextDouble() * (lejos - cerca);
			Vec3 p = this.suelo(desde.x + Math.cos(a) * r, desde.y, desde.z + Math.sin(a) * r);
			if (p != null) {
				return p;
			}
		}
		return null;
	}

	/** El suelo de la calle en ese punto, a una altura parecida; null si es una parcela, está ocupado o tiene techo. */
	final Vec3 suelo(double x, double alto, double z) {
		if (!Proteccion.ciudad(this.nivel, Mth.floor(x), Mth.floor(z)) || Plano.zona(Mth.floor(x), Mth.floor(z)) > 0) {
			return null;
		}
		for (int y = Mth.floor(alto) + 3; y > Mth.floor(alto) - 4; y--) {
			BlockPos p = new BlockPos(Mth.floor(x), y, Mth.floor(z));
			if (Cabecillas.vale(this.nivel, p, 2) && this.nivel.canSeeSky(p)) {
				return Vec3.atBottomCenterOf(p);
			}
		}
		return null;
	}

	/** Un sitio de esos desde el que se puede llegar andando a otro. */
	final Bicho nacePara(String especie, Vec3 meta, double cerca, double lejos) {
		for (int i = 0; i < 4; i++) {
			Vec3 p = this.hueco(meta, cerca, lejos);
			if (p == null) {
				return null;
			}
			Bicho b = this.nace(especie, p);
			if (b.vuela()) {
				b.guiado = true;
				b.setNoGravity(true);
				b.sale = p.add(0, 5, 0);
				b.llevar(b.sale);
				return b;
			}
			b.setOnGround(true); // Sin pisar el suelo no busca caminos.
			Path camino = b.getNavigation().createPath(BlockPos.containing(meta), 2);
			if (camino != null && camino.canReach()) {
				return b;
			}
			b.discard();
			this.bichos.remove(b);
		}
		return null;
	}

	/** Un tic hacia allí: a pie, por su camino; por el aire, recto y dando bandazos. */
	final void acerca(Bicho b, Vec3 meta, double ritmo) {
		if (!b.vuela()) {
			if ((this.t + b.getId()) % 6 == 0 || b.getNavigation().isDone()) {
				b.getNavigation().moveTo(meta.x, meta.y, meta.z, 1);
			}
			return;
		}
		Vec3 va = meta.add(0, 0.9, 0).subtract(b.position());
		double lejos = va.length(), vaiven = Math.sin((this.t + b.getId() * 7) * 0.35) * 0.09;
		if (lejos > 0.3) {
			Vec3 d = va.scale(ritmo / lejos);
			b.llevar(b.position().add(d.x - d.z * vaiven * 6, d.y + vaiven, d.z + d.x * vaiven * 6));
		}
	}

	/** Un bloque suelto que ve solo quien juega. */
	static final class Cosa extends FallingBlockEntity {
		private final BlockState bloque;
		private final UUID dueno;
		/** Lo que tarda en caer y el tic en que llega. */
		int tiempo, hasta;
		boolean trampa;
		Vec3 cae = Vec3.ZERO;
		/** Solo para Bedrock: en Java la dibuja {@link Caidas}. */
		boolean bedrock;
		Caidas.Bulto bulto;
		Caidas.Marca marca;

		Cosa(ServerLevel nivel, BlockState bloque, UUID dueno) {
			super(EntityTypes.FALLING_BLOCK, nivel);
			this.bloque = bloque;
			this.dueno = dueno;
			this.setNoGravity(true);
			this.noPhysics = true;
			this.disableDrop();
		}

		@Override
		public BlockState getBlockState() {
			return this.bloque == null ? super.getBlockState() : this.bloque;
		}

		@Override
		public void tick() {
			this.setOldPosAndRot();
			this.tickCount++;
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return j.getUUID().equals(this.dueno) && (!this.bedrock || Caidas.enBloque(j, this.bloque, this.trampa)) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	// --- Atrapar a un ladrón ----------------------------------------------------------------------------------

	/** Huye por la calle. Hay que tocarlo varias veces, porque se escurre; cada tanto se para a coger aire. */
	private static final class Atrapa extends Lance {
		private static final int CORRE = 90, RESUELLA = 28;
		private Bicho ladron;
		private int aire, libre;
		private double rapidez = 0.34;

		Atrapa(ServerPlayer j, Misiones.Paso p) {
			super(j, p, j.position(), 1);
		}

		@Override
		String instruccion() {
			return "&fPersigue " + al(this.p.bicho) + ": tócal" + (ella(this.p.bicho) ? "a" : "o") + " &e" + this.p.n + " veces";
		}

		@Override
		Vec3 rumbo() {
			return this.ladron == null ? null : this.ladron.position();
		}

		@Override
		void tick() {
			if (this.ladron == null || this.ladron.isRemoved()) {
				this.ladron = this.nacePara(this.p.bicho, this.j.position(), 5, 9);
				if (this.ladron == null) {
					return;
				}
				this.ladron.rapidez(this.rapidez).talla(this.p.talla > 0 ? this.p.talla : 1.25).setGlowingTag(true);
				this.libre = this.t + 10;
				this.aire = this.t + CORRE;
			}
			Bicho b = this.ladron;
			if (b.isInWater() && this.t >= this.libre) { // Lo ha tirado el empujón: sale por otro lado.
				Vec3 seco = this.hueco(this.j.position(), 5, 9);
				if (seco != null) {
					this.polvo(ParticleTypes.SPLASH, b.position().add(0, 0.5, 0), 20, 0.3, 0.3, 0.1);
					b.snapTo(seco.x, seco.y, seco.z, b.getYRot(), 0);
					b.getNavigation().stop();
				}
			}
			double lejos = b.distanceTo(this.j);
			if (this.t >= this.libre && lejos < 1.5) {
				this.pilla();
				return;
			}
			if (this.t % 40 == 0) {
				this.suena(b.voz("ambient", SoundEvents.FOX_AMBIENT), 0.5F, 1.3F);
			}
			if (this.t > this.aire) {
				b.getNavigation().stop();
				if (this.t % 6 == 0) {
					this.polvo(ParticleTypes.SPLASH, b.position().add(0, b.getBbHeight() + 0.1, 0), 5, 0.2, 0.05, 0.1);
				}
				if (this.t > this.aire + RESUELLA) {
					this.aire = this.t + CORRE;
				}
				return;
			}
			if (lejos > 16) { // Espera, para no perderse de vista.
				b.getNavigation().stop();
				b.mirarA(this.j.getX(), this.j.getZ());
				return;
			}
			if (b.getNavigation().isDone() || this.t % 24 == 0 && lejos < 7) {
				this.huye(b);
			}
		}

		/** Hacia el sitio que más lo aleje de quien lo persigue, sin salir de la zona. */
		private void huye(Bicho b) {
			Vec3 mejor = null;
			double nota = -1e9;
			for (int i = 0; i < 6; i++) {
				Vec3 p = this.hueco(b.position(), 7, 13);
				if (p == null) {
					continue;
				}
				double n = p.distanceTo(this.j.position()) - Math.max(0, p.distanceTo(this.centro) - 26) * 2
					- (p.subtract(b.position()).dot(this.j.position().subtract(b.position())) > 0 ? 8 : 0);
				if (n > nota) {
					nota = n;
					mejor = p;
				}
			}
			if (mejor != null) {
				b.getNavigation().moveTo(mejor.x, mejor.y, mejor.z, 1);
			}
		}

		private void pilla() {
			Bicho b = this.ladron;
			this.suena(b.voz("hurt", SoundEvents.FOX_HURT), 0.9F, 1.2F);
			this.polvo(ParticleTypes.CRIT, b.position().add(0, 0.6, 0), 14, 0.3, 0.3, 0.3);
			this.suma();
			if (b.isRemoved()) {
				return;
			}
			this.avisa("&a¡Bien! &fSe ha escapado: tócal" + (ella(this.p.bicho) ? "a" : "o") + " otra vez, llevas &e" + this.hechos + " de " + this.p.n);
			Vec3 va = b.position().subtract(this.j.position()).multiply(1, 0, 1);
			va = va.lengthSqr() < 0.01 ? this.j.getLookAngle().multiply(1, 0, 1) : va;
			va = va.normalize();
			b.getNavigation().stop();
			b.setDeltaMovement(va.x * 0.8, 0.45, va.z * 0.8);
			this.rapidez += 0.015;
			b.rapidez(this.rapidez);
			this.libre = this.t + 25;
			this.aire = this.t + CORRE;
		}

		@Override
		void golpe(Bicho b) {
			if (this.t >= this.libre) {
				this.pilla();
			}
		}
	}

	// --- Espantar a quien viene a por algo --------------------------------------------------------------------

	/** Llegan de todas partes a llevarse lo que hay en el centro. Un golpe los manda por los aires. */
	private static final class Espanta extends Lance {
		private static final int A_LA_VEZ = 5;
		private final BlockState guarda;
		private int otro;

		Espanta(ServerPlayer j, Misiones.Paso p) {
			super(j, p, j.position(), 4);
			this.guarda = bloque(p.bloque);
			Vec3 c = this.hueco(j.position(), 1.5, 5);
			if (c != null) {
				this.centro = c;
			}
			this.pone(this.guarda, this.centro).setGlowingTag(true);
			this.marca(this.centro, false);
		}

		@Override
		String instruccion() {
			return "&fGolpea a &e" + this.p.n + " " + varios(this.p.bicho) + " &fantes de que lleguen";
		}

		@Override
		Vec3 rumbo() {
			return this.centro.distanceTo(this.j.position()) > 6 ? this.centro : null;
		}

		@Override
		void tick() {
			if (this.t >= this.otro && this.vivos() < Math.min(A_LA_VEZ, 2 + this.hechos / 3)) {
				this.otro = this.t + Math.max(16, 42 - 2 * this.hechos);
				Bicho b = this.nacePara(this.p.bicho, this.centro, 10, 15);
				if (b != null) {
					b.rapidez(0.25 + Math.min(0.07, this.hechos * 0.006)).talla(this.p.talla > 0 ? this.p.talla : 1.2);
					this.polvo(ParticleTypes.CLOUD, b.position().add(0, 0.5, 0), 8, 0.3, 0.3, 0.03);
					this.suena(b.voz("ambient", SoundEvents.PARROT_AMBIENT), 0.6F, 1);
				}
			}
			for (Bicho b : List.copyOf(this.bichos)) {
				if (b.fuera > 0) {
					continue;
				}
				this.acerca(b, this.centro, 0.15 + Math.min(0.07, this.hechos * 0.006));
				if (b.position().distanceTo(this.centro) < 1.7) {
					this.bichos.remove(b);
					this.humo(b);
					this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, this.guarda), this.centro.add(0, 0.6, 0), 30, 0.3, 0.3, 0.1);
					this.suena(SoundEvents.GENERIC_EAT.value(), 0.9F, 0.9F);
					this.fallo("Ha llegado " + uno(this.p.bicho) + ".");
					if (this.vidas <= 0) {
						return;
					}
				} else if (this.t - b.desde > 20 * SEGUNDO) { // Se ha quedado atascado por el camino.
					this.bichos.remove(b);
					this.humo(b);
				}
			}
		}

		@Override
		void golpe(Bicho b) {
			this.despedir(b, 1.1);
			this.suma();
		}
	}

	// --- Golpear lo que asoma ---------------------------------------------------------------------------------

	/** Asoman del suelo un momento. Con «salta», son peces que saltan de la fuente. Entre ellos puede salir uno al que no hay que tocar. */
	private static final class Golpea extends Lance {
		private static final int SUBE = 5, VUELO = 34;
		private int otro;

		Golpea(ServerPlayer j, Misiones.Paso p) {
			super(j, p, j.position(), 1);
			if (p.salta) {
				JsonObject f = Boceto.DATOS.getAsJsonArray("particulas").get(0).getAsJsonObject();
				this.centro = new Vec3(f.get("x").getAsDouble(), f.get("y").getAsDouble(), f.get("z").getAsDouble());
			}
		}

		@Override
		String instruccion() {
			return "&fGolpea a &e" + this.p.n + " " + varios(this.p.bicho) + (this.p.salta ? " &fen el aire" : this.p.trampa != null ? "&f, no a los " + varios(this.p.trampa) : " &fsegún asomen");
		}

		private int dura() {
			return Math.max(24, 40 - this.hechos);
		}

		@Override
		void tick() {
			if (this.t >= this.otro && this.vivos() < (this.hechos < 3 ? 1 : this.hechos < 7 ? 2 : 3)) {
				this.otro = this.t + 14 + this.azar.nextInt(10);
				this.asoma();
			}
			for (Bicho b : List.copyOf(this.bichos)) {
				if (b.fuera == 0 && !(this.p.salta ? this.vuela(b) : this.sigue(b))) {
					this.bichos.remove(b);
					this.humo(b);
				}
			}
		}

		private void asoma() {
			Vec3 p = this.p.salta ? this.alrededor() : this.hueco(this.j.position(), 2, 6);
			if (p == null || this.centro.distanceTo(p) > 24) {
				p = this.hueco(this.centro, 2, 8);
			}
			if (p == null) {
				return;
			}
			boolean trampa = this.p.trampa != null && this.hechos > 0 && this.azar.nextInt(4) == 0;
			Bicho b = this.nace(trampa ? this.p.trampa : this.p.bicho, p);
			b.trampa = trampa;
			b.guiado = true;
			b.setNoGravity(true);
			b.talla(this.p.talla > 0 && !trampa ? this.p.talla : trampa ? 0.8 : 1.5);
			b.va = p;
			b.hasta = this.t + this.dura();
			if (this.p.salta) {
				b.sale = this.centro;
				b.setPos(b.sale);
				this.suena(SoundEvents.PLAYER_SPLASH, 0.6F, 1.3F);
				this.polvo(ParticleTypes.SPLASH, this.centro, 30, 0.5, 0.2, 0.2);
				return;
			}
			b.sale = p.add(0, -b.getBbHeight() - 0.1, 0);
			b.setPos(b.sale);
			b.mirarA(this.j.getX(), this.j.getZ());
			this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, this.nivel.getBlockState(BlockPos.containing(p).below())), p.add(0, 0.1, 0), 24, 0.3, 0.1, 0.1);
			this.suena(trampa ? SoundEvents.CREEPER_PRIMED : SoundEvents.ROOTED_DIRT_BREAK, 0.9F, 1);
		}

		/** Del lado de la fuente en el que está quien juega. */
		private Vec3 alrededor() {
			Vec3 va = this.j.position().subtract(this.centro);
			double a = Math.atan2(va.z, va.x) + (this.azar.nextDouble() - 0.5) * 1.7;
			for (int i = 0; i < 8; i++) {
				double r = 6 + this.azar.nextDouble() * 4;
				Vec3 p = this.suelo(this.centro.x + Math.cos(a) * r, this.j.getY(), this.centro.z + Math.sin(a) * r);
				if (p != null) {
					return p;
				}
				a += (this.azar.nextDouble() - 0.5) * 0.9;
			}
			return null;
		}

		private boolean sigue(Bicho b) {
			int lleva = this.t - b.desde, queda = b.hasta - this.t;
			double f = Math.clamp(Math.min(lleva, queda) / (double) SUBE, 0, 1);
			b.setPos(b.sale.lerp(b.va, f));
			b.mirarA(this.j.getX(), this.j.getZ());
			return queda > 0;
		}

		private boolean vuela(Bicho b) {
			int lleva = this.t - b.desde;
			if (lleva <= VUELO) {
				double f = lleva / (double) VUELO;
				Vec3 p = b.sale.lerp(b.va, f).add(0, Math.sin(Math.PI * f) * 3, 0);
				b.llevar(p);
				this.polvo(ParticleTypes.SPLASH, p, 2, 0.15, 0.15, 0.05);
				return true;
			}
			if (lleva % 6 == 0) {
				b.setYRot(b.getYRot() + 90);
				b.setPos(b.va.add(0, 0.25, 0));
				this.suena(SoundEvents.SALMON_FLOP, 0.5F, 1);
			} else if (lleva % 6 == 3) {
				b.setPos(b.va);
			}
			return lleva < VUELO + 18;
		}

		@Override
		void golpe(Bicho b) {
			if (!b.trampa) {
				this.despedir(b, 0.9);
				this.suma();
				return;
			}
			this.polvo(ParticleTypes.EXPLOSION, b.position().add(0, 0.8, 0), 3, 0.4, 0.4, 0);
			this.suena(SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 1.2F);
			this.empuja(this.j.position().subtract(b.position()), 1, 0.75);
			this.bichos.remove(b);
			b.discard();
			this.resta("¡Has golpeado a " + uno(this.p.trampa) + "!", "un acierto");
		}
	}

	// --- Recoger lo que cae del cielo -------------------------------------------------------------------------

	/** Un corro en el suelo dice dónde va a caer cada cosa: en los dorados hay que estar y de los rojos hay que apartarse. */
	private static final class Recoge extends Lance {
		private static final double ALTO = 20, ALCANCE = 2.2, ESTALLA = 3, APARTE = 5.5;
		private final List<Cosa> caen = new ArrayList<>();
		private int otro;

		Recoge(ServerPlayer j, Misiones.Paso p) {
			super(j, p, j.position(), 1);
		}

		@Override
		String instruccion() {
			return "&fPonte debajo de &e" + los(this.p.uno, this.p.varios);
		}

		@Override
		Vec3 rumbo() {
			return this.caen.stream().filter(c -> !c.trampa).findFirst().map(c -> c.cae).orElse(null);
		}

		@Override
		void tick() {
			if (this.t >= this.otro) {
				this.otro = this.t + Math.max(28, 46 - 2 * this.hechos);
				this.suelta();
			}
			for (Cosa c : List.copyOf(this.caen)) {
				int queda = c.hasta - this.t;
				if (queda > 0) {
					Vec3 va = c.cae.add(0, ALTO * queda / c.tiempo, 0);
					c.setPos(va);
					c.needsSync = true; // De estos bloques, el juego solo manda la posición una vez por segundo.
					c.bulto.mover(va);
					c.marca.cae(queda, c.tiempo);
					if (c.trampa && queda % 2 == 0) {
						this.polvo(ParticleTypes.LARGE_SMOKE, va.add(0, 1.8, 0), 2, 0.15, 0.3, 0.01);
					}
					continue;
				}
				this.llega(c);
				if (this.hechos >= this.p.n) {
					return;
				}
			}
		}

		private void suelta() {
			boolean trampa = this.p.trampa != null && this.hechos > 0 && this.azar.nextInt(3) == 0;
			Vec3 p = trampa ? this.suelo(this.j.getX(), this.j.getY(), this.j.getZ()) : null;
			for (int i = 0; i < 8 && !this.libre(p); i++) {
				p = i < 5 ? this.hueco(this.j.position(), 4, 10) : this.hueco(this.centro, 2, 14);
			}
			if (!this.libre(p)) {
				return;
			}
			Cosa c = new Cosa(this.nivel, bloque(trampa ? this.p.trampa : this.p.bloque), this.id);
			c.bedrock = true;
			c.trampa = trampa;
			this.pone(c, p.add(0, ALTO, 0));
			c.cae = p;
			c.tiempo = trampa ? 46 : Math.max(70, 96 - 4 * this.hechos); // El paquete, despacio; la trampa, a plomo.
			c.hasta = this.t + c.tiempo;
			c.bulto = Caidas.bulto(this.j, c.getBlockState(), c.position(), trampa);
			c.marca = this.marca(p, trampa);
			this.caen.add(c);
			this.suena(trampa ? SoundEvents.TNT_PRIMED : SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.5F, trampa ? 1.2F : 0.8F);
		}

		/** Cerca de donde empezó y sin pisar otra marca: encima de un cuadrado, un estallido no se entendería. */
		private boolean libre(Vec3 p) {
			return p != null && p.distanceTo(this.centro) <= 24 && this.caen.stream().allMatch(c -> c.cae.distanceTo(p) > APARTE);
		}

		private void llega(Cosa c) {
			double lejos = Math.hypot(this.j.getX() - c.cae.x, this.j.getZ() - c.cae.z);
			BlockState b = c.getBlockState();
			this.caen.remove(c);
			this.retira(c);
			c.bulto.quitar();
			this.retira(c.marca);
			if (c.trampa) {
				this.polvo(ParticleTypes.EXPLOSION, c.cae.add(0, 0.8, 0), 4, 0.8, 0.4, 0);
				this.suena(SoundEvents.GENERIC_EXPLODE.value(), 0.7F, 1.1F);
				if (lejos < ESTALLA) {
					this.empuja(this.j.position().subtract(c.cae), 1.1, 0.8);
					this.resta("¡Te ha dado " + this.p.malo + "!", this.p.uno);
				}
				return;
			}
			if (Math.max(Math.abs(this.j.getX() - c.cae.x), Math.abs(this.j.getZ() - c.cae.z)) < ALCANCE) {
				this.polvo(ParticleTypes.HAPPY_VILLAGER, c.cae.add(0, 1, 0), 12, 0.5, 0.5, 0);
				this.suma();
				return;
			}
			this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, b), c.cae.add(0, 0.3, 0), 40, 0.4, 0.3, 0.15);
			this.suena(b.getSoundType().getBreakSound(), 0.8F, 0.8F);
		}

		@Override
		void golpe(Bicho b) {
		}
	}

	// --- Torear -----------------------------------------------------------------------------------------------

	/** Avisa con una línea, embiste y se marea: entonces se le da. Si alcanza a quien juega, lo manda por los aires. */
	private static final class Torea extends Lance {
		private enum Hace {
			RONDA, APUNTA, EMBISTE, MAREO
		}

		private static final int FIJA = 8, MAREADA = 70;
		private Bicho fiera;
		private Hace hace = Hace.RONDA;
		private int cambia;
		private boolean tocado;
		private Vec3 va = Vec3.ZERO, antes = Vec3.ZERO;

		Torea(ServerPlayer j, Misiones.Paso p) {
			super(j, p, j.position(), 4);
		}

		@Override
		String instruccion() {
			return "&fEsquiva y golpea " + al(this.p.bicho) + " &eal marearse";
		}

		@Override
		Vec3 rumbo() {
			return this.fiera == null ? null : this.fiera.position();
		}

		private void pasa(Hace a) {
			this.hace = a;
			this.cambia = this.t;
		}

		/** Cada vez avisa con menos tiempo. */
		private int avisa() {
			return Math.max(20, 32 - 4 * this.hechos);
		}

		@Override
		void tick() {
			if (this.fiera == null || this.fiera.isRemoved()) {
				this.fiera = this.nacePara(this.p.bicho, this.j.position(), 7, 10);
				if (this.fiera == null) {
					return;
				}
				this.fiera.talla(this.p.talla > 0 ? this.p.talla : 1.8).rapidez(0.24);
				this.suena(this.fiera.voz("ambient", SoundEvents.GOAT_SCREAMING_AMBIENT), 1, 0.7F);
				this.pasa(Hace.RONDA);
			}
			Bicho b = this.fiera;
			int lleva = this.t - this.cambia;
			double lejos = b.distanceTo(this.j);
			switch (this.hace) {
				case RONDA -> {
					if (lejos > 9) {
						this.acerca(b, this.j.position(), 0);
					} else {
						b.getNavigation().stop();
						b.mirarA(this.j.getX(), this.j.getZ());
					}
					if (lleva > 16 && lejos < 13 && Math.abs(b.getY() - this.j.getY()) < 2.5 || lleva > 90) {
						b.getNavigation().stop();
						this.suena(b.voz("prepare_ram", b.voz("ambient", SoundEvents.GOAT_PREPARE_RAM)), 1, 0.8F);
						this.pasa(Hace.APUNTA);
					}
				}
				case APUNTA -> {
					if (lleva < this.avisa() - FIJA) {
						Vec3 d = this.j.position().subtract(b.position()).multiply(1, 0, 1);
						this.va = d.lengthSqr() < 0.01 ? this.va : d.normalize();
					}
					b.mirarA(b.getX() + this.va.x, b.getZ() + this.va.z);
					if (lleva % 3 == 0) {
						DustParticleOptions que = new DustParticleOptions(ROJO, 1.8F);
						for (double d = 1; d < 15; d += 0.8) {
							this.polvo(que, b.position().add(this.va.scale(d)).add(0, 0.25, 0), 1, 0.05, 0, 0);
						}
						this.polvo(ParticleTypes.CLOUD, b.position().add(0, 0.2, 0), 3, 0.4, 0.05, 0.02);
					}
					if (lleva >= this.avisa()) {
						this.tocado = false;
						this.antes = b.position();
						this.suena(SoundEvents.GOAT_LONG_JUMP, 1, 0.7F);
						this.pasa(Hace.EMBISTE);
					}
				}
				case EMBISTE -> {
					double rapidez = 0.62 + 0.05 * this.hechos;
					b.setDeltaMovement(this.va.x * rapidez, b.getDeltaMovement().y, this.va.z * rapidez);
					b.mirarA(b.getX() + this.va.x, b.getZ() + this.va.z);
					this.polvo(ParticleTypes.CLOUD, b.position().add(0, 0.2, 0), 3, 0.3, 0.1, 0.03);
					if (!this.tocado && b.getBoundingBox().inflate(0.35).intersects(this.j.getBoundingBox())) {
						this.tocado = true;
						this.suena(SoundEvents.GOAT_RAM_IMPACT, 1, 0.8F);
						this.empuja(this.va, 1.5, 0.85);
						this.fallo("Te ha embestido " + el(this.p.bicho) + ".");
						if (this.vidas <= 0) {
							return;
						}
					}
					boolean choca = lleva > 3 && b.position().distanceTo(this.antes) < 0.15;
					this.antes = b.position();
					if (choca || lleva > 19) {
						if (choca) {
							this.suena(SoundEvents.ANVIL_LAND, 0.5F, 0.7F);
						}
						if (this.tocado) {
							this.pasa(Hace.RONDA);
						} else {
							b.setGlowingTag(true);
							this.avisa("&a¡Ahora! &fGolpea " + al(this.p.bicho) + ": se ha mareado");
							this.pasa(Hace.MAREO);
						}
					}
				}
				case MAREO -> {
					b.setDeltaMovement(b.getDeltaMovement().multiply(0.4, 1, 0.4));
					b.setYHeadRot(b.yBodyRot + (float) Math.sin(this.t * 0.6) * 35);
					if (lleva % 6 == 0) {
						this.polvo(ParticleTypes.ENCHANTED_HIT, b.position().add(0, b.getBbHeight() + 0.3, 0), 8, 0.4, 0.1, 0.05);
					}
					if (lleva > MAREADA) {
						b.setGlowingTag(false);
						this.pasa(Hace.RONDA);
					}
				}
			}
		}

		@Override
		void golpe(Bicho b) {
			if (this.hace != Hace.MAREO) {
				this.avisa("&fTodavía no: espera a que embista y se maree");
				return;
			}
			b.setGlowingTag(false);
			this.polvo(ParticleTypes.CRIT, b.position().add(0, b.getBbHeight() / 2, 0), 24, 0.5, 0.5, 0.4);
			this.suena(SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.9F);
			this.suena(b.voz("hurt", SoundEvents.GOAT_HURT), 1, 0.8F);
			Vec3 va = b.position().subtract(this.j.position()).multiply(1, 0, 1).normalize();
			b.setDeltaMovement(va.x * 0.9, 0.5, va.z * 0.9);
			this.pasa(Hace.RONDA);
			this.suma();
		}
	}

	// --- Volar entre aros -------------------------------------------------------------------------------------

	/** Un chorro de aire lanza a quien lo pisa. Cada aro lo impulsa hacia el siguiente; si cae, vuelve al chorro sin perder los que lleva. */
	private static final class Vuela extends Lance {
		private static final double SALE = 1.75, RADIO = 1.8, PASA = 2.5, ZONA = 20;
		private static final int DURA = 7 * SEGUNDO;
		private Vec3 aro, mira = new Vec3(0, 0, 1);
		private Aros.Aro figura;
		private int lanzado;
		private boolean arriba;

		Vuela(ServerPlayer j, Misiones.Paso p) {
			super(j, p, j.position(), 1);
			for (int i = 0; i < 60; i++) {
				Vec3 c = this.hueco(j.position(), 2, 6 + i * 0.4);
				if (c != null && this.despejado(c)) {
					this.centro = c;
					break;
				}
			}
		}

		/** Si no hay tejados ni árboles encima ni alrededor. */
		private boolean despejado(Vec3 c) {
			for (int x = -6; x <= 6; x += 3) {
				for (int z = -6; z <= 6; z += 3) {
					if (this.nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(c.x) + x, Mth.floor(c.z) + z) > c.y + (Math.abs(x) + Math.abs(z) < 4 ? 1 : 7)) {
						return false;
					}
				}
			}
			return true;
		}

		@Override
		String instruccion() {
			return "&fPisa el chorro de aire y cruza &e" + this.p.n + " aros";
		}

		@Override
		Vec3 rumbo() {
			return this.arriba ? this.aro : this.centro;
		}

		@Override
		void tick() {
			if (this.t % 3 == 0) {
				this.polvo(ParticleTypes.CLOUD, this.centro.add(0, 0.3, 0), 3, 0.25, 0.1, 0.02);
				this.nivel.sendParticles(this.j, ParticleTypes.CLOUD, true, false, this.centro.x, this.centro.y + 0.5, this.centro.z, 0, 0, 1, 0, 0.5);
			}
			if (this.t % 8 == 0) {
				this.corro(this.centro, 1.3, 0x7FE0FF, 12);
			}
			if (this.arriba && this.t > this.lanzado + 12 && (this.j.onGround() || this.j.isInWater())) {
				this.arriba = false;
				this.aro = null;
				this.retira(this.figura);
				this.figura = null;
				this.avisa("&fVuelve al chorro de aire para seguir");
			}
			if (!this.arriba) {
				if (this.t > this.lanzado + 12 && this.j.onGround() && Math.hypot(this.j.getX() - this.centro.x, this.j.getZ() - this.centro.z) < 1.3 && Math.abs(this.j.getY() - this.centro.y) < 1.5) {
					this.lanza();
				}
				return;
			}
			if (this.t % 4 == 0 && this.figura == null) {
				this.pinta();
			}
			if (this.aro != null && this.j.position().add(0, 0.9, 0).distanceTo(this.aro) < PASA) {
				this.cruza();
			}
		}

		private void lanza() {
			this.arriba = true;
			this.lanzado = this.t;
			this.j.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, DURA, 0, false, false, false));
			this.empuja(Vec3.ZERO, 0, SALE);
			this.suena(SoundEvents.WIND_CHARGE_BURST.value(), 1, 0.9F);
			this.polvo(ParticleTypes.GUST, this.centro.add(0, 0.5, 0), 2, 0.2, 0.1, 0);
			Vec3 m = this.j.getLookAngle().multiply(1, 0, 1);
			this.mira = m.lengthSqr() < 0.01 ? this.mira : m.normalize();
			this.aro = this.centro.add(0, 12, 0);
			this.figura();
		}

		private void cruza() {
			this.polvo(ParticleTypes.FIREWORK, this.aro, 20, 0.6, 0.6, 0.1);
			this.suena(SoundEvents.ENDER_DRAGON_FLAP, 0.7F, 1.6F);
			Vec3 antes = this.aro;
			this.suma();
			if (this.hechos >= this.p.n) {
				return;
			}
			this.aro = this.otro(antes);
			this.figura();
			this.j.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, DURA, 0, false, false, false));
			this.empuja(this.aro.subtract(this.j.position()), 0.55, 0.62);
		}

		private void figura() {
			this.retira(this.figura);
			this.figura = this.aro(this.aro.add(0, -Aros.Pieza.ARO.alto(), 0));
		}

		/** El siguiente, a un lado o al otro y sin salir de la zona ni meterse en un edificio. */
		private Vec3 otro(Vec3 antes) {
			Vec3 mejor = null;
			for (int i = 0; i < 24; i++) {
				double a = Math.atan2(this.mira.z, this.mira.x) + (this.azar.nextDouble() - 0.5) * (1.6 + i * 0.2);
				Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a)), p = antes.add(d.x * 9, -1 + this.azar.nextDouble() * 2, d.z * 9);
				int suelo = this.nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.x), Mth.floor(p.z));
				if (p.y < suelo + 6) {
					p = new Vec3(p.x, suelo + 6, p.z);
				}
				if (p.y > antes.y + 3 || Math.hypot(p.x - this.centro.x, p.z - this.centro.z) > ZONA || !this.nivel.noCollision(new AABB(antes, p).inflate(1))) {
					continue;
				}
				mejor = p;
				this.mira = d;
				break;
			}
			if (mejor == null) { // Rodeado: vuelve hacia el chorro.
				this.mira = this.centro.subtract(antes).multiply(1, 0, 1).add(0.01, 0, 0).normalize();
				mejor = new Vec3(antes.x + this.mira.x * 7, antes.y, antes.z + this.mira.z * 7);
			}
			return mejor;
		}

		/** De frente a quien vuela, para que siempre se vea como un aro. */
		private void pinta() {
			Vec3 f = this.aro.subtract(this.j.getEyePosition());
			f = f.lengthSqr() < 0.01 ? new Vec3(0, 1, 0) : f.normalize();
			Vec3 lado = Math.abs(f.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(-f.z, 0, f.x).normalize(), alto = lado.cross(f);
			DustParticleOptions que = new DustParticleOptions(ORO, 2.2F);
			for (int i = 0; i < 22; i++) {
				double a = Math.PI * 2 * i / 22;
				this.polvo(que, this.aro.add(lado.scale(Math.cos(a) * RADIO)).add(alto.scale(Math.sin(a) * RADIO)), 1, 0, 0, 0);
			}
		}

		@Override
		void golpe(Bicho b) {
		}
	}

	// --- Llevar un encargo con alguien detrás -----------------------------------------------------------------

	/** Mientras se lleva un encargo, salen al paso y persiguen a quien lo lleva. Un golpe los aparta. */
	static final class Acoso extends Lance {
		private int otro = AVISO;

		private Acoso(ServerPlayer j, Misiones.Paso p) {
			super(j, p, j.position(), 3);
		}

		static void soltar(ServerPlayer j, Misiones.Paso p) {
			salir(j.getUUID());
			new Acoso(j, p).empezar();
		}

		@Override
		String instruccion() {
			return "&fGolpea a l" + (ella(this.p.acosan) ? "a" : "o") + "s &e" + varios(this.p.acosan) + " &fpara apartarl" + (ella(this.p.acosan) ? "a" : "o") + "s";
		}

		/** Va por media ciudad: no tiene zona. El tiempo lo lleva la misión. */
		@Override
		boolean lejos() {
			return false;
		}

		@Override
		void corta(String motivo) {
			this.quitar();
			Misiones.parar(this.j);
			cancela(this.j, this.p, true, motivo);
			VUELTAS.get(this.id).fuera |= !this.j.isAlive();
		}

		@Override
		int segundos() {
			return 1;
		}

		@Override
		void pierde(String motivo) {
			this.quitar();
			Misiones.fallar(this.j, "Te han alcanzado tres veces.");
		}

		@Override
		void tick() {
			if (this.t >= this.otro && this.vivos() < this.p.cuantos) {
				this.otro = this.t + 50;
				Bicho b = this.nacePara(this.p.acosan, this.j.position(), 9, 15);
				if (b != null) {
					b.rapidez(0.32).talla(1.2);
					this.suena(b.voz("growl", b.voz("ambient", SoundEvents.BEE_LOOP_AGGRESSIVE)), 0.9F, 1.1F);
				}
			}
			for (Bicho b : List.copyOf(this.bichos)) {
				if (b.fuera > 0) {
					continue;
				}
				this.acerca(b, this.j.position(), 0.235);
				double lejos = b.distanceTo(this.j);
				if (lejos < 1.3) {
					this.bichos.remove(b);
					this.empuja(this.j.position().subtract(b.position()), 0.7, 0.42);
					this.suena(b.voz("hurt", SoundEvents.PLAYER_ATTACK_STRONG), 0.8F, 0.8F);
					this.humo(b);
					this.fallo("Te ha alcanzado " + uno(this.p.acosan) + ".");
					if (this.vidas <= 0) {
						return;
					}
				} else if (lejos > 26) {
					this.bichos.remove(b);
					b.discard();
				}
			}
		}

		@Override
		void golpe(Bicho b) {
			this.despedir(b, 1.1);
		}
	}
}
