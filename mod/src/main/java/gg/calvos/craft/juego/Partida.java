package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Llamarada;
import gg.calvos.craft.ciudad.Utileria;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Util;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.Vec3;

/** Una partida de uno de los Juegos del Calvo: sus reglas. De llevar y traer a los jugadores se encarga {@link Juegos}. */
abstract class Partida {
	/** Los escenarios están en el mismo mundo, muy separados entre sí. */
	private static final int ENTRE = 512;

	/** Por debajo de 63 el juego pinta el cielo de negro. */
	private static final int ALTURA = 64;

	enum Tipo {
		CALVA("calva", "La calva resbaladiza", "Tira a los demás de la calva a bacalazos.", "Tira a los demás a bacalazos", BossEvent.BossBarColor.YELLOW, Calva::new),
		MENU("menu", "El menú del día", "El suelo que pisas se come. No te quedes quieto.", "No te quedes quieto", BossEvent.BossBarColor.GREEN, Menu::new),
		PATATA("sarten", "La patata caliente", "Golpea a alguien para pasarle la patata antes de que explote. El aceite resbala, y donde sale humo va a salir fuego.", "Golpea a alguien para pasarla", BossEvent.BossBarColor.RED, Patata::new),
		CREEPER("fortaleza", "El Rey Creeper", "Resistid cinco oleadas de criaturas y derrotad al rey entre todos.", "Resistid las oleadas", BossEvent.BossBarColor.GREEN, Fortaleza::new),
		DICE("plato", "Simón dice", "Obedece solo si lo dice Simón. Si lo dice otro, ni caso.", "Solo si lo dice Simón", BossEvent.BossBarColor.PURPLE, Dice::new),
		BROCHA("lienzo", "Brocha gorda", "Dos equipos. Gana el que más lienzo pinte.", "Pinta más que el otro equipo", BossEvent.BossBarColor.WHITE, Brocha::new),
		ESBIRROS("fortaleza", "Los esbirros", "Derrotad a los tres jefes de la guardia del Rey Creeper. Hacen falta tres jugadores.", "Derrotad a los tres jefes", BossEvent.BossBarColor.RED, Esbirros::new),
		GUARDIA("fortaleza", "La guardia de la fortaleza", "Defiende la fortaleza durante cinco oleadas. Si las superas, siguen llegando, cada vez más fuertes, hasta que caigas.", "Defiende la fortaleza", BossEvent.BossBarColor.RED, Guardia::new);

		final String escenario;
		final String nombre;
		private final String siempre, corto;
		final BossEvent.BossBarColor color;
		private final Function<ServerLevel, Partida> crear;

		Tipo(String escenario, String nombre, String reglas, String breve, BossEvent.BossBarColor color, Function<ServerLevel, Partida> crear) {
			this.escenario = escenario;
			this.nombre = nombre;
			this.siempre = reglas;
			this.corto = breve;
			this.color = color;
			this.crear = crear;
		}

		/** Cómo se juega. Durante una fiesta puede ser de otra manera (ver {@link Fiestas}). */
		String reglas() {
			return Fiestas.reglas(this, this.siempre);
		}

		/** Lo mismo en 30 letras: es lo que cabe en grande, bajo la cuenta atrás, en una ventana pequeña. */
		String breve() {
			return Fiestas.breve(this, this.corto);
		}

		/** En qué hueco del mundo está. Las estructuras no escriben el aire: cuando un escenario cambia de forma, estrena hueco. Del 0 al 6 ya no se usan, y el 8 tampoco. */
		int sitio() {
			return this == CREEPER || this == ESBIRROS || this == GUARDIA ? 7 : 9 + this.ordinal();
		}

		/** Como se escribe en la orden. */
		String clave() {
			return this.name().toLowerCase(java.util.Locale.ROOT);
		}

		/** Cuántos tienen que apuntarse. */
		int minimo() {
			return this == ESBIRROS ? 3 : this == MENU || this == CREEPER || this == DICE || this == GUARDIA ? 1 : 2;
		}

		/** Si lo puede convocar un jugador. El Rey Creeper solo sale en el {@link Asalto}. */
		boolean convocable() {
			return this != CREEPER;
		}

		/** Si sale en las votaciones. La guardia no: se empieza desde /juegos cuando se quiera. */
		boolean seVota() {
			return this.convocable() && this != GUARDIA;
		}

		/** Si guarda la mejor marca de quien juega sin compañía. */
		boolean conMarca() {
			return this == MENU || this == DICE;
		}

		/** Si se gana dejando fuera a los demás de uno en uno: entre dos, va al mejor de tres. */
		boolean rondas() {
			return this == CALVA || this == PATATA;
		}

		/** Lo que mide esa marca. */
		String medida(int n) {
			return this == DICE ? n + (n == 1 ? " orden" : " órdenes") : this == GUARDIA ? n + (n == 1 ? " oleada" : " oleadas") : n + " segundos";
		}

		Partida nueva(ServerLevel nivel) {
			return this.crear.apply(nivel);
		}
	}

	static final class Jugador {
		final ServerPlayer j;
		/** A dónde vuelve. */
		final Vec3 vuelta;
		final float giro;
		boolean vivo;
		/** Si ha llegado a jugar, o solo mira. */
		final boolean juega;
		/** En qué puesto ha quedado. */
		int puesto;
		/** Las rondas que ha perdido, si se juega al mejor de tres. */
		int perdidas;
		int golpeado = -100;
		int golpea = -100;
		/** El último que le ha dado, para saber quién lo ha tirado. */
		Jugador autor;
		/** Los segundos que ha estado en juego, y en cuántos de ellos hacía algo. */
		private int segundos, activos;
		private float miraba = Float.NaN;

		Jugador(ServerPlayer j, Vec3 vuelta, float giro, boolean juega) {
			this.j = j;
			this.vuelta = vuelta;
			this.giro = giro;
			this.juega = juega;
			this.vivo = juega;
		}

		String nombre() {
			return this.j.getGameProfile().name();
		}

		/** Una vez por segundo, mientras sigue en juego. Que lo empujen no cuenta: tiene que mover la cámara o pulsar algo. */
		void observar() {
			float mira = this.j.getYRot() * 31 + this.j.getXRot();
			this.segundos++;
			if (mira != this.miraba && !Float.isNaN(this.miraba) || Util.getMillis() - this.j.getLastActionTime() < 5000) {
				this.activos++;
			}
			this.miraba = mira;
		}

		/** Ha jugado de verdad: quien entra y se queda quieto no cobra. */
		boolean participa() {
			return this.activos * 2 >= this.segundos;
		}
	}

	private static final JsonObject ESCENARIOS = Boceto.json("juegos.json");
	/** Cuántas rebanadas del entorno hay puestas en cada escenario que lo tiene, por el hueco que ocupa: dos juegos pueden compartirlo. */
	private static final Map<Integer, Integer> RODEADOS = new HashMap<>();

	/** A cuántos bloques del centro se pone quien mira. */
	private static final int MIRADOR = 16;

	final Tipo tipo;
	final ServerLevel nivel;
	final JsonObject datos;
	final int cx;
	final int suelo;
	final int grada;
	final RandomSource azar;
	final List<Jugador> todos = new ArrayList<>();
	/** Tics desde que se puede jugar. */
	int t;
	/** Lo que se lee encima de la barra de objetos, y hasta cuándo. */
	private String aviso = "";
	private int avisoHasta;

	Partida(Tipo tipo, ServerLevel nivel) {
		this.tipo = tipo;
		this.nivel = nivel;
		this.datos = ESCENARIOS.getAsJsonObject(tipo.escenario);
		this.cx = tipo.sitio() * ENTRE;
		this.suelo = ALTURA + this.datos.get("suelo").getAsInt();
		this.grada = ALTURA + this.datos.get("grada").getAsInt();
		this.azar = nivel.getRandom();
	}

	/** Lo esculpido de todos los escenarios, al arrancar el servidor. */
	static void utileria(ServerLevel nivel) {
		Utileria.olvidar();
		Set<Integer> hechos = new HashSet<>();
		for (Tipo q : Tipo.values()) {
			if (!hechos.add(q.sitio())) {
				continue;
			}
			Utileria.preparar(nivel, ESCENARIOS.getAsJsonObject(q.escenario), q.sitio() * ENTRE, ALTURA);
		}
	}

	BlockPos esquina() {
		var e = this.datos.getAsJsonArray("esquina");
		return new BlockPos(this.cx + e.get(0).getAsInt(), ALTURA + e.get(1).getAsInt(), e.get(2).getAsInt());
	}

	/** Chunks alrededor del centro que hay que tener cargados. */
	int chunks() {
		return this.datos.has("entorno") ? this.datos.getAsJsonArray("entorno").size() / 2 : 3;
	}

	/** Coloca una rebanada de lo que rodea al escenario, donde no llega nadie. Solo hace falta una vez desde que arranca el servidor. @return si ha colocado alguna */
	boolean rodear() {
		int n = RODEADOS.getOrDefault(this.tipo.sitio(), 0);
		if (!this.datos.has("entorno") || n >= this.datos.getAsJsonArray("entorno").size()) {
			return false;
		}
		if (this.nivel.getServer().getTickCount() % 4 != 0) {
			return true; // despacio: cada rebanada son unos doce mil bloques
		}
		var e = this.datos.getAsJsonArray("entorno").get(n).getAsJsonArray();
		var esquina = new BlockPos(this.cx + e.get(0).getAsInt(), ALTURA + e.get(1).getAsInt(), e.get(2).getAsInt());
		var plantillas = this.nivel.getServer().getStructureTemplateManager();
		var cual = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "juegos/entorno/" + n);
		plantillas.get(cual).orElseThrow().placeInWorld(this.nivel, esquina, esquina, new StructurePlaceSettings().setKnownShape(true), this.nivel.getRandom(), Block.UPDATE_CLIENTS);
		plantillas.remove(cual);
		int total = this.datos.getAsJsonArray("entorno").size(), ancho = 16;
		this.rodeada(this.cx + (n - total / 2) * ancho, ancho);
		RODEADOS.put(this.tipo.sitio(), n + 1);
		return true;
	}

	/** Ya está puesta esa rebanada del entorno. */
	void rodeada(int x, int ancho) {}

	/** La altura en el mundo de una del archivo. */
	int alto(int y) {
		return ALTURA + y;
	}

	/** El sitio de salida de uno de los que juegan, mirando al centro. */
	Vec3 salida(int i, int n) {
		double a = Math.PI * 2 * i / n, r = this.datos.get("salida").getAsDouble();
		return this.encima(this.cx + 0.5 + Math.cos(a) * r, 0.5 + Math.sin(a) * r);
	}

	/** Desde donde se ve todo el escenario: en el aire, asomado a él. Al norte no, si lo tapa el escenario. */
	Vec3 mirador() {
		int tapa = this.datos.has("sin_grada") ? this.datos.get("sin_grada").getAsInt() : 0;
		double a = Math.toRadians(-90 + tapa + this.azar.nextDouble() * (360 - 2 * tapa));
		return new Vec3(this.cx + 0.5 + Math.cos(a) * MIRADOR, this.suelo + 13, 0.5 + Math.sin(a) * MIRADOR);
	}

	/** Lo más bajo que puede volar ahí quien mira: sobre el escenario, por encima de los que juegan. */
	double minima(ServerPlayer j) {
		if (this.lejos(j) > 24) {
			return this.grada - 3;
		}
		return this.vivos().stream().mapToDouble(p -> p.j.getY()).max().orElse(this.suelo + 1) + 5;
	}

	Vec3 encima(double x, double z) {
		return new Vec3(x, this.nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)), z);
	}

	double lejos(ServerPlayer j) {
		return Math.hypot(j.getX() - this.cx - 0.5, j.getZ() - 0.5);
	}

	List<Jugador> vivos() {
		return this.todos.stream().filter(p -> p.vivo).toList();
	}

	/** Los que no se han ido, jueguen o miren. Quien sale sigue en {@link #todos}, pero ya no ve ni oye la partida. */
	List<Jugador> dentro() {
		return this.todos.stream().filter(Juegos::sigue).toList();
	}

	long jugaban() {
		return this.todos.stream().filter(p -> p.juega).count();
	}

	void avisar(String texto, int ticks) {
		this.aviso = texto;
		this.avisoHasta = this.t + ticks;
	}

	/** Lo que lee cada uno encima de la barra de objetos, o nada. */
	String linea(Jugador p) {
		return this.t < this.avisoHasta ? this.aviso : "";
	}

	void suena(SoundEvent cual, float tono) {
		this.dentro().forEach(p -> Juegos.sonar(p.j, cual, 0.8F, tono));
	}

	void polvo(ParticleOptions que, Vec3 donde, int cuantas, double ancho, double alto, double fuerza) {
		this.nivel.sendParticles(que, true, false, donde.x, donde.y, donde.z, cuantas, ancho, alto, ancho, fuerza);
	}

	/** Empuja de verdad: a un jugador lo mueve su propio juego, así que se le manda. */
	static void empujar(Jugador p, double x, double z, double fuerza, double arriba) {
		double largo = Math.max(1.0E-3, Math.hypot(x, z));
		Juegos.mover(p.j, new Vec3(x / largo * fuerza, arriba, z / largo * fuerza));
	}

	/** Un objeto del juego: no se come ni se gasta. */
	static ItemStack objeto(Item cual, String nombre, String que) {
		ItemStack i = new ItemStack(cual);
		i.set(DataComponents.ITEM_NAME, Texto.de(nombre));
		i.set(DataComponents.LORE, new ItemLore(List.of(Texto.de(que))));
		i.remove(DataComponents.CONSUMABLE);
		i.remove(DataComponents.FOOD);
		i.remove(DataComponents.ATTRIBUTE_MODIFIERS); // Todas golpean al mismo ritmo.
		return i;
	}

	/** Lo que lleva mientras juega, en la primera casilla. */
	abstract ItemStack arma();

	void equipar(Jugador p) {
		p.j.getInventory().setItem(0, this.arma());
	}

	abstract void tick();

	/** Cuando uno golpea a otro y los dos siguen en juego. */
	abstract void golpe(Jugador a, Jugador v);

	/** Cuando uno golpea a algo que no es un jugador. @return si el golpe es de verdad y lo resuelve Minecraft */
	boolean tocar(Jugador a, Entity e) {
		return false;
	}

	/** Cuando alguien da con un tomate a algo que no es un jugador. */
	void tomate(ServerPlayer j, Entity e) {
	}

	/** Si aquí se pierde salud y se puede caer; en los demás juegos siempre está llena. */
	boolean sangra() {
		return false;
	}

	/** Solo si se sangra: si ese daño cuenta. */
	boolean permite(LivingEntity victima, DamageSource fuente) {
		return false;
	}

	/** Solo si se sangra: cuánto hace ese daño. */
	float dano(LivingEntity victima, DamageSource fuente, float cuanto) {
		return cuanto;
	}

	/** Solo si se sangra: se ha quedado sin salud. Ya se le ha devuelto. */
	void cae(Jugador p) {
	}

	/** Cuando un jugador que sigue en juego usa lo que lleva en la mano. @return si el juego se encarga */
	boolean usar(Jugador p, ItemStack que) {
		return false;
	}

	/** Cuando da en algo lo que ha lanzado un jugador que sigue en juego. @param v a quién, o null si ha dado en otra cosa; @param iba hacia dónde volaba */
	void diana(Jugador a, Jugador v, Vec3 donde, Vec3 iba) {
	}

	/** Lo que se apunta como marca al jugar sin compañía. */
	int marca() {
		return this.t / 20;
	}

	/** Si se juega por equipos: ganan o pierden a la vez los de cada uno. */
	boolean equipos() {
		return false;
	}

	/** Los que quedan; si se acaba el tiempo entre dos, el que menos rondas haya perdido. */
	List<Jugador> ganan() {
		List<Jugador> l = this.vivos();
		int menos = l.stream().mapToInt(p -> p.perdidas).min().orElse(0);
		return l.stream().filter(p -> p.perdidas == menos).toList();
	}

	/** Si han empezado dos y siguen los dos, en un juego de rondas. */
	boolean alMejorDeTres() {
		return this.tipo.rondas() && this.jugaban() == 2 && this.vivos().size() == 2;
	}

	/** Ha perdido una ronda y sigue jugando. */
	void repetir(Jugador p) {
	}

	/** Las rondas que lleva y las que lleva el otro: «1 a 0». */
	String marcador(Jugador p) {
		return this.vivos().stream().filter(o -> o != p).mapToInt(o -> o.perdidas).sum() + " a " + p.perdidas;
	}

	/** Solo en las de equipos: quién gana, en 13 letras, y por cuánto. */
	String resultado() {
		return "";
	}

	String tanteo() {
		return "";
	}

	/** Si es de todos contra el juego: ganan o pierden a la vez. */
	boolean juntos() {
		return false;
	}

	/** Solo en las de todos juntos. */
	boolean gana() {
		return false;
	}

	/** Con el escenario puesto y los jugadores dentro, antes de la cuenta atrás. */
	void preparar() {
	}

	/** Al terminar, antes de los premios; durante la celebración, cada tic; y al cerrar, pase lo que pase. */
	void rematar() {
	}

	void despues() {
	}

	void recoger() {
	}

	/** Lo que se lee en la barra de arriba. */
	String barra() {
		if (this.alMejorDeTres()) {
			return this.vivos().stream().map(p -> "&f" + p.nombre() + " &e" + (this.marcador(p).charAt(0))).collect(java.util.stream.Collectors.joining(" &7· "));
		}
		return "&f" + this.tipo.nombre + (this.jugaban() == 1 ? " &7· &e" + this.t / 20 + " s" : " &7· &fQuedan &e" + this.vivos().size());
	}

	/** Si ya no está encima del escenario. */
	abstract boolean caido(ServerPlayer j);

	abstract String frase(Jugador p);

	/** Lo que queda por delante, de 0 a 1. */
	abstract float queda();

	boolean acabada() {
		return this.vivos().size() <= (this.jugaban() == 1 ? 0 : 1) || this.queda() <= 0;
	}

	/** Lo que se dice de alguien que cae; {@code %s} es su nombre y {@code %a}, el de quien lo ha tirado. */
	String elegir(Jugador p, String[] solo, String[] conAutor) {
		boolean tirado = p.autor != null && this.t - p.golpeado < 5 * 20 && conAutor.length > 0;
		String[] l = tirado ? conAutor : solo;
		String f = l[this.azar.nextInt(l.length)].replace("%s", "&e" + p.nombre() + "&f");
		return tirado ? f.replace("%a", "&6" + p.autor.nombre() + "&f") : f;
	}

	// --- La calva resbaladiza -------------------------------------------------------------------------

	/** Encima de una cabeza gigante: champú que resbala, estornudos y bacalazos cada vez más fuertes. */
	private static final class Calva extends Partida {
		private static final int DURA = 150 * 20;
		private static final int FINAL = 110 * 20;
		private static final int CADA = 14 * 20;
		private static final int AVISO = 45;
		private static final double RADIO = 14;
		private static final String[] SOLO = {
			"%s se ha resbalado con el champú.", "%s ha perdido pie. Y la dignidad.", "%s ha durado menos que un peine en esta cabeza.",
			"Hostia la que se ha dado %s.", "%s se ha caído como el pelo: sin avisar."
		};
		private static final String[] CON_AUTOR = {
			"%a le ha dado a %s un bacalazo de campeonato.", "%a ha mandado a %s a tomar por saco.", "%s ha probado el bacalao de %a. Venía sin espinas.",
			"%a le ha hecho a %s un lavado con caída incluida."
		};
		private int estornudo = -1;
		private int sigue = 6 * 20;
		private int vez;

		Calva(ServerLevel nivel) {
			super(Tipo.CALVA, nivel);
		}

				@Override
		Vec3 salida(int i, int n) {
			double a = Math.toRadians(-12 + 204.0 * (i + 0.5) / n), r = n > 12 && i % 2 == 0 ? 6 : 10;
			return this.encima(this.cx + 0.5 + Math.cos(a) * r, 0.5 + Math.sin(a) * r);
		}

		@Override
		ItemStack arma() {
			return objeto(Items.COD, "&bBacalao de guerra", "&7Golpea a los demás para tirarlos");
		}

		@Override
		void tick() {
			if (this.t == this.sigue) {
				if (this.vez++ % 2 == 0 && this.t < FINAL) {
					this.champu();
				} else {
					this.estornudo = this.t + AVISO;
					this.avisar("&e&l¡Va a estornudar! &fAgáchate", AVISO);
					this.suena(SoundEvents.PANDA_PRE_SNEEZE, 0.6F);
				}
				this.sigue = this.t + (this.t < FINAL ? CADA / 2 : 5 * 20);
			}
			if (this.t == this.estornudo) {
				this.estornudar();
			}
			// El champú va escurriendo hacia abajo: cada vez queda menos piel seca, y de fuera hacia dentro.
			if (this.t % 4 == 0) {
				double dentro = Math.max(3, RADIO - this.t / 240.0);
				double a = this.azar.nextDouble() * Math.PI * 2, r = dentro + this.azar.nextDouble() * (RADIO - dentro + 2);
				this.enjabonar(Mth.floor(this.cx + 0.5 + Math.cos(a) * r), Mth.floor(0.5 + Math.sin(a) * r));
			}
		}

		private void champu() {
			this.avisar("&b&l¡Champú! &fEl hielo resbala", 40);
			this.suena(SoundEvents.SLIME_SQUISH, 0.7F);
			for (int k = 0; k < 3 + this.t / 700; k++) {
				double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * 11;
				int x = Mth.floor(this.cx + Math.cos(a) * r), z = Mth.floor(Math.sin(a) * r);
				for (int dx = -3; dx <= 3; dx++) {
					for (int dz = -3; dz <= 3; dz++) {
						if (dx * dx + dz * dz <= 8) {
							this.enjabonar(x + dx, z + dz);
						}
					}
				}
				this.polvo(ParticleTypes.CLOUD, this.encima(x + 0.5, z + 0.5), 14, 1.4, 0.3, 0.02);
			}
		}

		private void enjabonar(int x, int z) {
			BlockPos p = new BlockPos(x, this.nivel.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
			if (p.getY() > this.suelo - 9 && Math.hypot(x - this.cx, z) < RADIO + 4 && this.nivel.getBlockState(p).is(Blocks.DYED_TERRACOTTA.white())) {
				this.nivel.setBlock(p, Blocks.PACKED_ICE.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}

		private void estornudar() {
			this.suena(SoundEvents.PANDA_SNEEZE, 0.5F);
			this.polvo(ParticleTypes.CLOUD, new Vec3(this.cx + 0.5, this.suelo + 1, 0.5), 60, 6, 0.6, 0.12);
			for (Jugador p : this.vivos()) {
				boolean firme = p.j.isShiftKeyDown() && p.j.onGround();
				double fuerza = (firme ? 0.16 : 0.62) + (this.t > FINAL ? 0.004 * (this.t - FINAL) / 20.0 * 5 : 0);
				empujar(p, p.j.getX() - this.cx - 0.5 + this.azar.nextDouble() - 0.5, p.j.getZ() - 0.5 + this.azar.nextDouble() - 0.5, fuerza, firme ? 0.1 : 0.5);
			}
			this.avisar("&e&l¡Achís!", 25);
		}

		/** Vuelve a la cabeza, con el otro donde estuviera. */
		@Override
		void repetir(Jugador p) {
			p.autor = null;
			Juegos.llevar(p, this.salida(this.vivos().indexOf(p), 2));
		}

		@Override
		void golpe(Jugador a, Jugador v) {
			double fuerza = 0.72 + 0.85 * this.t / DURA + (a.j.isSprinting() ? 0.22 : 0);
			Vec3 mira = a.j.getLookAngle();
			empujar(v, mira.x, mira.z, fuerza, 0.4);
			this.nivel.playSound(null, v.j.blockPosition(), SoundEvents.COD_FLOP, SoundSource.PLAYERS, 1, 0.8F + this.azar.nextFloat() * 0.3F);
			this.nivel.playSound(null, v.j.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.8F, 1);
		}

		@Override
		boolean caido(ServerPlayer j) {
			return j.getY() < this.suelo - 9 || this.lejos(j) > 16.9; // La piel llega a 16: quien toca el pelo ya ha resbalado.
		}

		@Override
		String frase(Jugador p) {
			return this.elegir(p, SOLO, CON_AUTOR);
		}

		@Override
		float queda() {
			return 1 - (float) this.t / DURA;
		}
	}

	// --- El menú del día ------------------------------------------------------------------------------

	/** Tres platos, uno debajo de otro. Lo que se pisa desaparece. */
	private static final class Menu extends Partida {
		private static final int DURA = 240 * 20;
		private static final int GRACIA = 60;
		private static final int TARDA = 10;
		/** Cuándo empieza a comer también el que manda en la mesa. */
		private static final int PRISA = 60 * 20;
		private static final String[] SOLO = {
			"%s no ha llegado ni al café.", "%s se ha caído del plato.", "%s ha acabado en el mantel, como una mancha de vino.",
			"%s se ha quedado sin postre y sin suelo.", "%s ha pagado la cuenta. Con los dientes."
		};
		private static final String[] CON_AUTOR = {"%a ha echado a %s de la mesa.", "%s se ha tragado un eructo de %a."};
		private final int[] pisos;
		private final double plato;
		private final Map<BlockPos, Integer> mordido = new HashMap<>();

		Menu(ServerLevel nivel) {
			super(Tipo.MENU, nivel);
			var l = this.datos.getAsJsonArray("pisos");
			this.pisos = new int[] {ALTURA + l.get(0).getAsInt(), ALTURA + l.get(1).getAsInt(), ALTURA + l.get(2).getAsInt()};
			this.plato = this.datos.get("plato").getAsDouble();
		}

		@Override
		ItemStack arma() {
			ItemStack i = objeto(Items.WIND_CHARGE, "&aEructo", "&7Lánzalo a otro para apartarlo, o a tus pies para saltar más");
			i.setCount(2);
			return i;
		}

		private boolean esPiso(int y) {
			return y == this.pisos[0] || y == this.pisos[1] || y == this.pisos[2];
		}

		@Override
		void tick() {
			if (this.t > GRACIA) {
				for (Jugador p : this.vivos()) {
					int y = Mth.floor(p.j.getY() - 0.3);
					if (!this.esPiso(y) || !p.j.onGround()) {
						continue;
					}
					for (int x = Mth.floor(p.j.getX() - 0.3); x <= Mth.floor(p.j.getX() + 0.3); x++) {
						for (int z = Mth.floor(p.j.getZ() - 0.3); z <= Mth.floor(p.j.getZ() + 0.3); z++) {
							this.mordido.putIfAbsent(new BlockPos(x, y, z), this.t + TARDA);
						}
					}
				}
			}
			if (this.t == PRISA) {
				this.avisar("&c&l¡La cocina cierra! &fSe llevan los platos", 60);
				this.suena(SoundEvents.BELL_BLOCK, 0.8F);
			}
			if (this.t > PRISA && this.t % 2 == 0) {
				Set<Integer> con = new HashSet<>();
				this.vivos().forEach(p -> con.add(p.j.getY() > this.pisos[0] - 1 ? this.pisos[0] : p.j.getY() > this.pisos[1] - 1 ? this.pisos[1] : this.pisos[2]));
				for (int y : con) {
					for (int k = 0; k < 1 + (this.t - PRISA) / 300; k++) {
						double a = this.azar.nextDouble() * Math.PI * 2, r = Math.sqrt(this.azar.nextDouble()) * this.plato;
						this.mordido.putIfAbsent(new BlockPos(Mth.floor(this.cx + 0.5 + Math.cos(a) * r), y, Mth.floor(0.5 + Math.sin(a) * r)), this.t + TARDA);
					}
				}
			}
			this.mordido.entrySet().removeIf(e -> {
				if (e.getValue() > this.t) {
					return false;
				}
				BlockState b = this.nivel.getBlockState(e.getKey());
				if (!b.isAir()) {
					Vec3 c = Vec3.atCenterOf(e.getKey());
					this.nivel.setBlock(e.getKey(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
					this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, b), c, 6, 0.3, 0.2, 0.02);
					if (this.azar.nextInt(3) == 0) {
						this.nivel.playSound(null, e.getKey(), SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 0.45F, 0.8F + this.azar.nextFloat() * 0.5F);
					}
				}
				return true;
			});
		}

		@Override
		void golpe(Jugador a, Jugador v) {
			Vec3 mira = a.j.getLookAngle();
			empujar(v, mira.x, mira.z, 0.3, 0.2);
			this.nivel.playSound(null, v.j.blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.8F, 1);
		}

		@Override
		boolean caido(ServerPlayer j) {
			return j.getY() < this.pisos[2] - 4 || this.lejos(j) > 24;
		}

		@Override
		String frase(Jugador p) {
			return this.elegir(p, SOLO, CON_AUTOR);
		}

		@Override
		float queda() {
			return 1 - (float) this.t / DURA;
		}
	}

	// --- La patata caliente ---------------------------------------------------------------------------

	/** En una sartén, quien tiene la patata la pasa de un golpe. Cada ronda explotan todas las que haya. */
	private static final class Patata extends Partida {
		private static final int DESCANSO = 3 * 20;
		private static final int MECHA = 20 * 20;
		private static final int MECHA_MINIMA = 9 * 20;
		/** Lo que tarda en poder devolverse a quien la acaba de pasar. */
		private static final int VUELTA = 25;
		/** Una por cada tantos jugadores. */
		private static final int REPARTO = 6;
		private static final int DURA = 6 * 60 * 20;
		/** Lo que avisa el humo antes de la llama, y a cuántos bloques alcanza. */
		private static final int HUMO = 22;
		private static final double QUEMA = 1.7;
		private static final String[] FRASES = {
			"A %s le ha explotado en las manos.", "%s ya es puré.", "%s se ha comido la patata. Y estaba que ardía.", "%s ha quedado en su punto: crujiente por fuera.",
			"%s: guarnición para dos personas.", "A %s le han dejado los huevos rotos."
		};
		private final Map<Jugador, Integer> llevan = new HashMap<>();
		private final Map<Jugador, Jugador> deQuien = new HashMap<>();
		private int ronda;
		private int empieza = DESCANSO;
		private int explota;
		private final List<Fuego> fuegos = new ArrayList<>();
		private int prende = 6 * 20;

		Patata(ServerLevel nivel) {
			super(Tipo.PATATA, nivel);
		}

		/** Un punto por el que va a salir fuego. */
		private static final class Fuego {
			private final Vec3 donde;
			private int faltan = HUMO;
			private Llamarada llama;
			/** A cada uno lo lanza una vez. */
			private final Set<Jugador> lanzados = new HashSet<>();

			Fuego(Vec3 donde) {
				this.donde = donde;
			}
		}

		/** La mitad busca a alguien, para que nadie se quede quieto; también encima de la comida. */
		private void prender() {
			List<Jugador> l = this.vivos();
			int cuantos = 1 + l.size() / 6;
			this.prende = this.t + Math.max(35, 80 - 8 * this.ronda) + this.azar.nextInt(20);
			for (int i = 0; i < cuantos && !l.isEmpty(); i++) {
				double x, z;
				if (this.azar.nextBoolean()) {
					Jugador p = l.get(this.azar.nextInt(l.size()));
					x = p.j.getX();
					z = p.j.getZ();
				} else {
					double a = this.azar.nextDouble() * Math.PI * 2, r = 14 * Math.sqrt(this.azar.nextDouble());
					x = this.cx + 0.5 + Math.cos(a) * r;
					z = 0.5 + Math.sin(a) * r;
				}
				Vec3 c = this.encima(x, z);
				if (Math.hypot(x - this.cx - 0.5, z - 0.5) > 15 || this.fuegos.stream().anyMatch(f -> f.donde.distanceTo(c) < 4)) {
					continue;
				}
				this.fuegos.add(new Fuego(c));
				this.nivel.playSound(null, BlockPos.containing(c), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.9F, 1.5F);
			}
		}

		private void arder() {
			if (this.t >= this.prende) {
				this.prender();
			}
			for (Iterator<Fuego> i = this.fuegos.iterator(); i.hasNext(); ) {
				Fuego f = i.next();
				if (f.faltan-- > 0) {
					if (f.faltan % 2 == 0) {
						for (int k = 0; k < 8; k++) {
							double a = Math.PI * 2 * k / 8 + f.faltan * 0.1;
							this.polvo(ParticleTypes.SMOKE, f.donde.add(Math.cos(a) * QUEMA, 0.1, Math.sin(a) * QUEMA), 1, 0.05, 0.02, 0.005);
						}
						this.polvo(ParticleTypes.LARGE_SMOKE, f.donde.add(0, 0.3, 0), 4, 0.35, 0.3, 0.02);
					}
					continue;
				}
				if (f.llama == null) {
					f.llama = new Llamarada(this.nivel, f.donde.x, f.donde.y, f.donde.z, this.azar.nextInt(360));
					this.polvo(ParticleTypes.LAVA, f.donde.add(0, 0.4, 0), 8, 0.4, 0.2, 0);
					this.polvo(ParticleTypes.FLAME, f.donde.add(0, 1, 0), 20, 0.4, 0.8, 0.06);
					this.nivel.playSound(null, BlockPos.containing(f.donde), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2F, 0.8F);
				}
				if (f.llama.tick()) {
					f.llama.quitar();
					i.remove();
					continue;
				}
				for (Jugador p : this.vivos()) {
					double x = p.j.getX() - f.donde.x, z = p.j.getZ() - f.donde.z, y = p.j.getY() - f.donde.y;
					if (Math.hypot(x, z) < QUEMA && y > -1.5 && y < 3 && f.lanzados.add(p)) {
						double a = this.azar.nextDouble() * Math.PI * 2;
						boolean centro = Math.hypot(x, z) < 0.2;
						empujar(p, centro ? Math.cos(a) : x, centro ? Math.sin(a) : z, 0.55, 0.95);
						Juegos.sonar(p.j, SoundEvents.PLAYER_HURT_ON_FIRE, 0.8F, 1);
					}
				}
			}
		}

		@Override
		void rematar() {
			this.recoger();
		}

		@Override
		void recoger() {
			this.fuegos.stream().filter(f -> f.llama != null).forEach(f -> f.llama.quitar());
			this.fuegos.clear();
			TituloVisible.ocultar(List.of());
		}

		/** En el suelo de la sartén y con sitio delante: nadie empieza con la cara en una patata frita. */
		@Override
		Vec3 salida(int i, int n) {
			Vec3 mejor = super.salida(i, n);
			for (int k = 0; k < 60; k++) {
				double a = Math.PI * 2 * (i + (k % 5 - 2) * 0.15) / n, r = 13 - k / 5;
				Vec3 p = this.encima(this.cx + 0.5 + Math.cos(a) * r, 0.5 + Math.sin(a) * r);
				boolean libre = p.y == this.suelo + 1;
				for (int d = 1; d <= 4 && libre; d++) {
					libre = this.encima(p.x - Math.cos(a) * d, p.z - Math.sin(a) * d).y <= this.suelo + 2;
				}
				if (libre) {
					return p;
				}
			}
			return mejor;
		}

		@Override
		ItemStack arma() {
			// No un palo: con el modpack, es la herramienta de Litematica y muestra sus textos.
			return objeto(Items.WOODEN_SHOVEL, "&fEspátula", "&7Aparta a quien se acerque. Si te pasan la patata, golpea para soltarla");
		}

		// --- En Carnaval, todos con la misma máscara y una patata en la mano: hay que descubrir quién lleva la que quema.

		/** Cada cuánto echa humo quien la lleva, si van con máscara. */
		private static final int SENAL = 50;
		private final boolean mascaras = Fiestas.regla(Tipo.PATATA, "mascaras");

		/** Entre dos no hay nada que descubrir: se ve como siempre. */
		private boolean aEscondidas() {
			return this.mascaras && this.vivos().size() > 2;
		}

		/** La misma para todos: si alguien juega sin los gráficos del servidor, una cabeza que también ve él. */
		private ItemStack mascara() {
			boolean dibujada = this.todos.stream().allMatch(p -> PaqueteRecursos.tiene(p.j) || Bedrock.es(p.j));
			ItemStack i = objeto(dibujada ? Items.PAPER : Items.PIGLIN_HEAD, "&dMáscara", "&7La llevan todos");
			if (dibujada) {
				i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, Fiestas.mascara()));
			}
			return i;
		}

		private void disfrazar(Jugador p) {
			p.j.setItemSlot(EquipmentSlot.HEAD, this.mascara());
			EquipmentSlot[] huecos = {EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
			Item[] prendas = {Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS};
			for (int k = 0; k < 3; k++) {
				ItemStack i = objeto(prendas[k], "&dDisfraz", "&7El mismo para todos");
				i.set(DataComponents.DYED_COLOR, new DyedItemColor(0x3A2A66));
				p.j.setItemSlot(huecos[k], i);
			}
		}

		@Override
		void equipar(Jugador p) {
			p.j.getInventory().setItem(0, this.mascaras ? objeto(Items.BAKED_POTATO, "&fPatata templada", "&7Esta no quema. Aparta con ella a quien se acerque") : this.arma());
		}

		private void dar(Jugador p, Jugador de) {
			this.llevan.put(p, this.t);
			this.deQuien.put(p, de);
			p.j.getInventory().setItem(0, objeto(Items.BAKED_POTATO, "&c&lPatata caliente", "&7Golpea a alguien para pasársela"));
			if (!this.aEscondidas()) {
				p.j.setItemSlot(EquipmentSlot.HEAD, objeto(Items.TNT, "&cMecha", "&7Le queda poco"));
				p.j.addEffect(new MobEffectInstance(MobEffects.GLOWING, MECHA + 40, 0, false, false));
			}
			p.j.addEffect(new MobEffectInstance(MobEffects.SPEED, MECHA + 40, 2, false, false));
			Juegos.titulo(p.j, "&c&l¡La patata!", "&fGolpea a alguien para pasársela", 0, 25, 8);
			Juegos.sonar(p.j, SoundEvents.TNT_PRIMED, 0.9F, 1.2F);
		}

		private void quitar(Jugador p) {
			this.llevan.remove(p);
			this.deQuien.remove(p);
			p.j.setItemSlot(EquipmentSlot.HEAD, this.mascaras ? this.mascara() : ItemStack.EMPTY);
			p.j.removeEffect(MobEffects.GLOWING);
			this.equipar(p);
			this.correr(p);
		}

		private void correr(Jugador p) {
			p.j.removeEffect(MobEffects.SPEED);
			p.j.addEffect(new MobEffectInstance(MobEffects.SPEED, DURA, 0, false, false));
		}

		@Override
		void tick() {
			if (this.t == 1) {
				this.vivos().forEach(this::correr);
				if (this.mascaras) {
					this.vivos().forEach(this::disfrazar);
					TituloVisible.ocultar(this.vivos().stream().map(p -> p.j.getUUID()).toList());
				}
			}
			this.arder();
			this.llevan.keySet().removeIf(p -> !p.vivo);
			if (this.explota == 0) {
				if (this.t >= this.empieza) {
					this.repartir();
				}
				return;
			}
			if (this.llevan.isEmpty()) { // Se ha ido quien la llevaba.
				this.explota = 0;
				this.empieza = this.t + DESCANSO;
				return;
			}
			int faltan = this.explota - this.t;
			if (faltan <= 0) {
				this.explotar();
				return;
			}
			int cada = faltan > 160 ? 20 : faltan > 60 ? 10 : 4;
			if (faltan % cada == 0) {
				for (Jugador p : this.llevan.keySet()) {
					this.nivel.playSound(null, p.j.blockPosition(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.PLAYERS, 1.2F, faltan > 60 ? 1 : 1.6F);
				}
			}
			boolean aEscondidas = this.aEscondidas();
			if (aEscondidas ? this.t % SENAL < 8 && this.t % 4 == 0 : this.t % 3 == 0) {
				// El humo la señala también en Bedrock, donde no se ve el brillo.
				for (Jugador p : this.llevan.keySet()) {
					Vec3 c = p.j.position().add(0, 2.5, 0);
					if (!aEscondidas) {
						this.polvo(ParticleTypes.FLAME, c, 3, 0.15, 0.2, 0.01);
					}
					this.polvo(ParticleTypes.LARGE_SMOKE, c, 2, 0.12, 0.3, 0.01);
				}
			}
		}

		private void repartir() {
			this.ronda++;
			List<Jugador> l = new ArrayList<>(this.vivos());
			Collections.shuffle(l, new java.util.Random(this.azar.nextLong()));
			this.explota = this.t + Math.max(MECHA_MINIMA, MECHA - 40 * (this.ronda - 1));
			l.stream().limit((l.size() + REPARTO - 1) / REPARTO).forEach(p -> this.dar(p, null));
		}

		private void explotar() {
			List<Jugador> caen = List.copyOf(this.llevan.keySet());
			caen.forEach(this::quitar);
			this.llevan.clear();
			this.explota = 0;
			this.empieza = this.t + DESCANSO;
			for (Jugador p : caen) {
				Vec3 c = p.j.position().add(0, 1, 0);
				this.polvo(ParticleTypes.EXPLOSION_EMITTER, c, 1, 0, 0, 0);
				this.polvo(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.WOOL.yellow().defaultBlockState()), c, 60, 0.6, 0.6, 0.2);
				for (Jugador otro : this.vivos()) {
					double d = otro.j.position().distanceTo(p.j.position());
					if (!caen.contains(otro) && d < 5) {
						empujar(otro, otro.j.getX() - p.j.getX(), otro.j.getZ() - p.j.getZ(), 1.1 - d * 0.15, 0.45);
					}
				}
			}
			this.suena(SoundEvents.GENERIC_EXPLODE.value(), 1);
			Juegos.eliminar(caen);
		}

		@Override
		void golpe(Jugador a, Jugador v) {
			Vec3 mira = a.j.getLookAngle();
			Integer desde = this.llevan.get(a);
			if (desde == null || this.llevan.containsKey(v)) {
				empujar(v, mira.x, mira.z, 0.4, 0.25);
				this.nivel.playSound(null, v.j.blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.8F, 1);
				return;
			}
			if (this.deQuien.get(a) == v && this.t - desde < VUELTA) {
				return;
			}
			this.quitar(a);
			this.dar(v, a);
			Juegos.sonar(a.j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8F, 0.8F);
		}

		@Override
		boolean caido(ServerPlayer j) {
			if (j.getY() < this.suelo - 1 || this.lejos(j) > 20.5) { // De la sartén no se cae: si alguien se sale, vuelve al centro.
				Vec3 c = this.encima(this.cx + 0.5, 0.5);
				j.teleportTo(c.x, c.y, c.z);
			}
			return false;
		}

		@Override
		String linea(Jugador p) {
			if (this.explota == 0) {
				return this.t < 20 ? "" : (this.alMejorDeTres() ? "&fRondas: &e" + this.marcador(p) + " &7· " : "") + "&fSiguiente patata en &e" + Math.max(1, (this.empieza - this.t + 19) / 20);
			}
			int s = (this.explota - this.t + 19) / 20;
			if (this.llevan.containsKey(p)) {
				return "&c&lExplota en " + s + " &f· Golpea a alguien";
			}
			if (this.aEscondidas()) {
				return (this.llevan.size() == 1 ? "&fAlguien lleva la patata" : "&f" + this.llevan.size() + " llevan la patata") + " &7· &f" + s;
			}
			List<String> l = this.llevan.keySet().stream().limit(3).map(Jugador::nombre).toList();
			return "&fLa patata: &c" + String.join("&f, &c", l) + " &7· &f" + s;
		}

		@Override
		String frase(Jugador p) {
			return this.elegir(p, FRASES, new String[0]);
		}

		@Override
		float queda() {
			return this.explota == 0 ? 1 : Mth.clamp((float) (this.explota - this.t) / MECHA, 0.01F, 1);
		}
	}

	static UUID id(Jugador p) {
		return p.j.getUUID();
	}
}
