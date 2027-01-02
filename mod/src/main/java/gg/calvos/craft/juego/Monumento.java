package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Estatua;
import gg.calvos.craft.juego.Caprichos.Capricho;
import gg.calvos.craft.juego.Recompensas.Pieza;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Las obras de la ciudad, en el orden en que se hacen: estatuas que se levantan por fases con las monedas que quiera aportar cada uno. Cada una empieza una semana después de terminar la anterior.
 * Lo que recibe quien aporta está en {@link Recompensas}, y lo que se ve en la calle, en {@link Estatua}.
 */
public enum Monumento implements StringRepresentable {
	CALVA("calva", "Gran Calva", true, "en el Barrio Norte", Items.GOLDEN_SHOVEL, "gold_block", new Capricho("pelon", "Pelón", 0, 0xFFC93C),
		new Pieza("Casco", "Casco de la obra", "casco", "el casco", "El casco de la obra. Es decorativo: no protege.", Items.LEATHER_HELMET),
		new Pieza("Bigote", "Bigote de la Gran Calva", "bigote", "el bigote", "El bigote de oro de la estatua. Es decorativo: no protege.", Items.GOLD_INGOT),
		new Pieza("Laurel", "Laurel de la Gran Calva", "laurel", "", "Corona de oro para los cinco que más aporten a la obra.", Items.GOLDEN_HELMET)),
	KRAKEN("kraken", "kraken", false, "en el Barrio Este", Items.TRIDENT, "red_concrete", new Capricho("lobo", "Lobo de mar", 0, 0xFF8A80),
		new Pieza("Parche", "Parche del kraken", "parche", "el parche", "Un parche de pirata, con su pendiente. Es decorativo: no protege.", Items.INK_SAC),
		new Pieza("Tricornio", "Tricornio del kraken", "tricornio", "el tricornio", "El sombrero de un capitán pirata. Es decorativo: no protege.", Items.LEATHER_HELMET),
		new Pieza("Pulpo", "Pulpo de oro del kraken", "pulpo", "", "Un pulpo de oro para los cinco que más aporten a la obra.", Items.GOLDEN_HELMET)),
	DRAGON("dragon", "dragón", false, "en el Barrio Oeste", Items.DIAMOND_SWORD, "dark_prismarine", new Capricho("domadragones", "Domadragones", 0, 0x62E0AE),
		new Pieza("Cuernos", "Cuernos del dragón", "cuernos", "los cuernos", "Una diadema de escamas con los cuernos del dragón. Es decorativa: no protege.", Items.GOAT_HORN),
		new Pieza("Casco", "Casco del dragón", "casco", "el casco", "La cabeza del dragón, con los colmillos sobre la frente. Es decorativo: no protege.", Items.DRAGON_HEAD),
		new Pieza("Cría", "Cría de oro del dragón", "cria", "", "Una cría de dragón de oro para los cinco que más aporten a la obra.", Items.GOLDEN_HELMET)),
	GOLEM("golem", "gólem", false, "en el Barrio Sur", Items.POPPY, "mossy_cobblestone", new Capricho("guardian", "Guardián", 0, 0x7FD6FF),
		new Pieza("Flores", "Corona de flores del gólem", "flores", "la corona de flores", "Una corona de amapolas, margaritas y acianos. Es decorativa: no protege.", Items.POPPY),
		new Pieza("Casco", "Casco del gólem", "casco", "el casco", "La cabeza del gólem, con musgo y su larga nariz. Es decorativo: no protege.", Items.IRON_HELMET),
		new Pieza("Nube", "Nube de oro del gólem", "nube", "", "El gato Nube, de oro, para los cinco que más aporten a la obra.", Items.GOLDEN_HELMET));

	public static final int FASES = 5;
	/** Lo que se pide por cada jugador que ha venido esta semana, y cuántos se cuentan como mínimo. */
	private static final int POR_JUGADOR = 1000, MINIMO = 3;
	/** Lo que queda siempre por aportar cuando se rebaja una meta, para que la fase la complete alguien. */
	private static final int RESTO = 500;
	/** Al terminar una obra, los días que el regalo de Ivy es doble. Empiezan al día siguiente, para que cuenten enteros también para quien ya ha recogido el de hoy. */
	private static final int FIESTA = 3;
	/** Los días que pasan desde que se termina una obra hasta que empieza la siguiente. */
	private static final int ESPERA = 7;
	private static final int CADA = 20 * 20;
	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.of("es", "ES"));

	/** Se guarda con las cuentas. La meta se fija al empezar cada fase y nunca sube a mitad (ver {@link #rebajar}). */
	static final class Estado {
		/** La primera obra está siempre empezada. */
		boolean empezada;
		int fase;
		int lleva;
		int meta;
		/** El lunes de la semana en que se fijó o se revisó la meta, o 0 si aún no se ha revisado nunca. */
		long semana;
		/** El día en que se terminó. */
		long fin;
		/** Si los premios por puesto piden una aportación mínima: no en las obras que se terminaron antes de pedirla. */
		boolean conMinimo;
	}

	/** Con lo que se guarda, y el nombre de sus modelos. */
	public final String clave;
	private final String nombre;
	private final boolean femenino;
	/** En qué barrio está, para decir dónde encontrarla. */
	private final String donde;
	/** Lo que llevan en la mano las figuras de los cinco primeros. */
	public final Item enMano;
	/** La parte de arriba de su miniatura para quien no ve los modelos. */
	final String bloque;
	/** El que se consigue al aportar: no se vende. */
	final Capricho titulo;
	/** Lo que se lleva en la cabeza, del más común al más raro. */
	final List<Pieza> piezas;

	Monumento(String clave, String nombre, boolean femenino, String donde, Item enMano, String bloque, Capricho titulo, Pieza... piezas) {
		this.clave = clave;
		this.nombre = nombre;
		this.femenino = femenino;
		this.donde = donde;
		this.enMano = enMano;
		this.bloque = bloque;
		this.titulo = titulo;
		this.piezas = List.of(piezas);
	}

	@Override
	public String getSerializedName() {
		return this.clave;
	}

	// --- Cómo se nombra -----------------------------------------------------------------------------------

	/** «la Gran Calva», «el kraken». */
	public String el() {
		return (this.femenino ? "la " : "el ") + this.nombre;
	}

	/** Para empezar una frase o de título: «La Gran Calva», «El kraken». */
	public String titular() {
		return (this.femenino ? "La " : "El ") + this.nombre;
	}

	/** Para una pestaña: «Gran Calva», «Kraken». */
	String rotulo() {
		return Character.toUpperCase(this.nombre.charAt(0)) + this.nombre.substring(1);
	}

	/** «de la Gran Calva», «del kraken». */
	public String de() {
		return (this.femenino ? "de la " : "del ") + this.nombre;
	}

	/** «a la Gran Calva», «al kraken». */
	public String a() {
		return (this.femenino ? "a la " : "al ") + this.nombre;
	}

	/** «en el Barrio Norte». */
	String donde() {
		return this.donde;
	}

	// --- En qué punto está ---------------------------------------------------------------------------------

	private Estado estado() {
		return Parcelas.obra(this);
	}

	private Monumento anterior() {
		return this.ordinal() == 0 ? null : values()[this.ordinal() - 1];
	}

	public boolean empezada() {
		return this.ordinal() == 0 || this.estado().empezada;
	}

	/** Las que están terminadas, de 0 a {@link #FASES}. */
	public int fase() {
		return Math.min(FASES, this.estado().fase);
	}

	public boolean terminada() {
		return this.fase() == FASES;
	}

	public int lleva() {
		return this.estado().lleva;
	}

	public int meta() {
		Estado e = this.estado();
		if (e.meta == 0) {
			e.meta = porGente();
			e.semana = Economia.semana();
		}
		return e.meta;
	}

	private static int porGente() {
		return POR_JUGADOR * Math.max(MINIMO, Parcelas.activos());
	}

	/** Lo que hay que haber aportado, como mínimo, para los premios por puesto. */
	int minimo() {
		return this.terminada() && !this.estado().conMinimo ? 0 : Recompensas.MINIMO;
	}

	/** Si ya se sabe que se va a hacer: las que están empezadas y la siguiente a la última terminada. Las demás no se anuncian. */
	public boolean anunciada() {
		return this.empezada() || this.anterior().terminada();
	}

	/** El día en que empieza. Solo para las anunciadas. */
	private long inicio() {
		return this.anterior().estado().fin + ESPERA;
	}

	/** «5 de enero». */
	public String fecha() {
		return this.dia().format(FECHA);
	}

	public LocalDate dia() {
		return LocalDate.ofEpochDay(Math.max(this.inicio(), Economia.hoy()));
	}

	/** La última que se ha empezado. */
	static Monumento actual() {
		return Arrays.stream(values()).filter(Monumento::empezada).reduce((a, b) -> b).orElseThrow();
	}

	/** La que está anunciada y aún no ha empezado, o null. */
	static Monumento pendiente() {
		return Arrays.stream(values()).filter(m -> m.anunciada() && !m.empezada()).findFirst().orElse(null);
	}

	/** De la que se habla ahora: la anunciada o, si no hay ninguna, la última que se ha empezado. */
	static Monumento ultima() {
		return anunciadas().getLast();
	}

	/** Las que se pueden visitar en el menú. */
	static List<Monumento> anunciadas() {
		return Arrays.stream(values()).filter(Monumento::anunciada).toList();
	}

	static Stream<Capricho> titulos() {
		return Arrays.stream(values()).map(m -> m.titulo);
	}

	/** Si ese día el regalo de Ivy es doble. */
	static boolean fiesta(long dia) {
		return Arrays.stream(values()).mapToLong(m -> m.estado().fin).anyMatch(fin -> fin > 0 && dia > fin && dia <= fin + FIESTA);
	}

	/** Los nombres de quienes más han aportado, de más a menos. */
	public List<String> mecenas(int cuantos) {
		return Parcelas.mecenas(this, cuantos).stream().map(e -> Parcelas.nombre(e.getKey())).toList();
	}

	// --- Lo que cambia ------------------------------------------------------------------------------------

	/** Empieza la obra siguiente cuando le toca. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		actual().rebajar(servidor);
		Monumento m = pendiente();
		if (m == null || Economia.hoy() < m.inicio()) {
			return;
		}
		m.estado().empezada = true;
		Parcelas.guardar();
		Estatua.de(m).actualizar(servidor.overworld(), false);
		anunciar("Empieza la obra " + m.de() + ".", "Está " + m.donde + " y la levantamos entre todos. Quien aporte monedas recibirá premios.", true);
	}

	/** Una vez por semana, la meta baja si ha venido menos gente que cuando se fijó. Se comparan semanas, así que vale aunque el servidor no estuviera encendido el lunes. */
	private void rebajar(MinecraftServer servidor) {
		Estado e = this.estado();
		if (this.terminada() || e.meta == 0 || e.semana == Economia.semana()) {
			return;
		}
		int pide = Math.max(porGente(), e.lleva + RESTO);
		// Las metas de antes de guardar la semana esperan al lunes siguiente.
		boolean baja = e.semana > 0 && pide < e.meta;
		if (baja) {
			e.meta = pide;
		}
		e.semana = Economia.semana();
		Parcelas.guardar();
		if (baja) {
			Estatua.de(this).actualizar(servidor.overworld(), false);
		}
	}

	/** Nunca se cobra más de lo que falta para completar la fase. @return lo que ha aportado, o 0 si no se puede */
	int aportar(ServerPlayer j, int cuantas) {
		UUID id = j.getUUID();
		if (!this.empezada() || this.terminada()) {
			return 0;
		}
		int n = Math.min(cuantas, this.meta() - this.lleva());
		if (n <= 0 || !Parcelas.pagar(id, n, "Obra de la ciudad")) {
			return 0;
		}
		Estado e = this.estado();
		e.lleva += n;
		boolean estreno = e.lleva >= e.meta;
		if (estreno) {
			e.fase++;
			e.lleva = e.meta = 0;
			if (this.terminada()) {
				e.fin = Economia.hoy();
				e.conMinimo = true;
			}
		}
		Parcelas.aportar(id, this, n);
		Recompensas.retratar(j);
		Estatua.de(this).actualizar(CalvosCraft.servidor().overworld(), estreno);
		if (estreno) {
			this.celebrar();
		}
		return n;
	}

	private void celebrar() {
		if (!this.terminada()) {
			anunciar("Fase " + this.fase() + " " + this.de() + " completada.", "Gracias a quienes han aportado monedas.", false);
			return;
		}
		Monumento m = pendiente();
		if (m != null) {
			Estatua.de(m).preparar(CalvosCraft.servidor().overworld());
		}
		anunciar(this.titular() + " está " + (this.femenino ? "terminada" : "terminado") + ".",
			(Recompensas.primeros(this).isEmpty() ? "" : "Quienes más han aportado ya tienen su figura en la plaza. Los tres primeros reciben además la miniatura. ") + "Desde mañana, el regalo diario de Ivy será doble durante tres días."
				+ (m == null ? "" : " La obra siguiente, " + m.el() + ", empieza el " + m.fecha() + "."), false);
	}

	private static void anunciar(String que, String mas, boolean boton) {
		MutableComponent aviso = Texto.destacado("obra", "&f&l" + que + " &f" + mas + (boton ? " " : ""));
		if (boton) {
			aviso.append(Texto.boton("&a[Ver la obra]", "/monedas estatua", "&7Progreso de la obra y premios por aportar"));
		}
		for (ServerPlayer j : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j) && Notificaciones.quiere(j, Notificaciones.Tipo.JUGADORES)) {
				j.sendSystemMessage(aviso);
				j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 0.9F);
			}
		}
		Discord.ivy("🏗️ **" + que + "** " + mas);
	}
}
