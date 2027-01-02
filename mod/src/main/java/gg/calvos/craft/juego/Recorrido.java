package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.red.AvisoPayload;
import gg.calvos.craft.red.PeticionPayload;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * El pasaporte: doce planes para que quien llega nuevo conozca lo que se puede hacer. Cada uno deja un sello, paga una vez y se marca solo al hacerlo, en cualquier orden.
 * Nada es obligatorio: se le invita con una tarjeta de vez en cuando ({@link #invitar}) y, si acepta, la línea de arriba lo guía ({@link #linea}).
 * El sello y su pago se guardan a la vez, en {@link Parcelas.Cuenta#sellos}, que no se borra nunca. El encargo de Lola está en {@link Trompeta}.
 */
public final class Recorrido {
	static final String TITULO = "Pasaporte", FIGURA = "pasaporte", TARJETA = "recorrido", CLAVE = "pasaporte";
	static final int PAGA = 25;
	/** El título de quien lo completa. */
	static final Caprichos.Capricho DE_LA_CASA = new Caprichos.Capricho("casa", "De la casa", 0, 0xFFA873);

	private static final String MOTIVO = "Recorrido", SERIE = "sello:";
	/** Lo que hay que colocar para «Tu primera obra». */
	private static final int BLOQUES = 10;
	/** Cuándo se invita: al rato de entrar, poco después de un sello y, si no, de vez en cuando. */
	private static final int AL_ENTRAR = 3 * 60 * 20, TRAS_SELLO = 15 * 20, CADA = 25 * 60 * 20;
	private static final int A_LA_VISTA = 30 * 20, AVISO = 7 * 20;
	/** Con tantos «Ahora no» en un día, se calla hasta mañana; con tantos días así, para siempre. */
	private static final int RECHAZOS = 3, DIAS = 3;
	private static final int GUIA = 15 * 60 * 20;
	/** Más allá, se va en poste de viaje. */
	private static final double ANDANDO = 160;
	private static final String[] CIFRAS = {"", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once"};
	private static final String[] MESES = {"ENE", "FEB", "MAR", "ABR", "MAY", "JUN", "JUL", "AGO", "SEP", "OCT", "NOV", "DIC"};

	/** En el orden en el que se proponen: tres por página del pasaporte. */
	enum Sello {
		IVY("ivy", "chest", "Ivy", "Conoce a Ivy", "Está en la plaza. Haz clic en ella y recoge tu primer regalo.", "Regalo de bienvenida", "Te espera en la plaza con un regalo.", "Conoce a Ivy en la plaza"),
		PARCELA("parcela", "grass_block", "Tu parcela", "Elige tu parcela", "La primera es gratuita y solo construyes tú, salvo que des permiso a alguien.", "", "La primera es gratuita.", "Elige tu parcela"),
		CONSTRUIR("concurso", "bricks", "Tu primera obra", "Haz tu primera obra", "Abre el baúl morado de tu parcela y coloca diez bloques.", "1 tirada gratis", "Coloca diez bloques en tu parcela.", "Construye en tu parcela"),
		TROMPETA("trompeta", "calvoscraft:arma/trompeta", "La trompeta", "La trompeta de Lola", "Lola te presta su trompeta. Tócala por el barrio y devuélvesela.", "¤300 de descuento en Musicalvos", "Tócala por el barrio y consigue un descuento.", "Toca la trompeta"),
		CALVOMATICA("calvomatica", "calvoscraft:premio_tirada", "Calvomática", "Prueba la Calvomática", "Usa tu tirada gratis en la máquina que hay junto a la fuente.", "Un premio sorpresa", "Tienes una tirada gratis.", "Usa tu tirada gratis"),
		VECINO("vecinos", "filled_map", "Un vecino", "Ayuda a un vecino", "Completa la primera misión de quien quieras. Busca la exclamación.", "¤40 de su misión", "Completa su primera misión.", "Ayuda a un vecino"),
		FIESTA("fiesta", "calvoscraft:fiesta/bola", "Party Club Sahur", "Vete de fiesta", "Baila en La Pista o hazte una foto en el fotomatón.", "", "Baila en La Pista o hazte una foto.", "Baila en La Pista"),
		CASINO("ruleta", "calvoscraft:premio_monedas", "Casino", "Gira la rueda del Casino", "La primera tirada del día es gratuita.", "Lo que salga en la rueda", "La primera tirada del día es gratuita.", "Gira la rueda gratis"),
		PARTIDA("juego_dice", "tnt", "Una partida", "Juega una partida", "Apúntate a uno de los Juegos del Calvo. También puedes jugar a solas.", "", "Apúntate a uno de los Juegos del Calvo.", "Juega una partida"),
		SALVAJE("salvaje", "spyglass", "Mundo salvaje", "Sal de la ciudad", "Viaja con «/salvaje», elige un sitio y guárdalo con «/casa guardar».", "", "Explora y guarda un sitio al que volver.", "Explora el mundo salvaje"),
		MERCADO("mercado", "emerald", "El Mercado", "Vende en el Mercado", "Lleva a Candela lo que consigas fuera de la muralla.", "Lo que pague Candela", "Candela te compra lo que consigas fuera.", "Vende en el Mercado"),
		SEGUNDO("regalo", "clock", "Segundo día", "Vuelve mañana", "Ivy te guarda otro regalo. Mejoran cada día seguido que vengas.", "Segundo regalo", "Ivy te guarda otro regalo.", "Recoge tu segundo regalo");

		/** @see Titulos la miniatura; el icono es para quien no lleva el modpack; la nota del tablón tiene dos líneas de unas trece letras */
		final String figura, icono, nombre, largo, que, premio, invita, nota;

		Sello(String figura, String icono, String nombre, String largo, String que, String premio, String invita, String nota) {
			this.figura = figura;
			this.icono = icono;
			this.nombre = nombre;
			this.largo = largo;
			this.que = que;
			this.premio = premio;
			this.invita = invita;
			this.nota = nota;
		}

		String clave() {
			return this.name().toLowerCase(java.util.Locale.ROOT);
		}

		/** En las tarjetas, donde caben unas 19 letras. */
		private String rotulo() {
			return this == TROMPETA ? this.largo : this.nombre;
		}

		private static Sello de(String clave) {
			for (Sello s : values()) {
				if (s.clave().equals(clave)) {
					return s;
				}
			}
			return null;
		}
	}

	static final int TODOS = Sello.values().length;

	/** Lo que solo importa mientras está conectado. */
	private static final class Estado {
		/** Adónde se le guía, hasta cuándo y con qué misión en marcha: si empieza otra, manda la misión. */
		Sello guia;
		int hasta;
		String mision;
		/** Los que ha dejado para más tarde. */
		final Set<Sello> luego = EnumSet.noneOf(Sello.class);
		int invita;
		int bloques;
	}

	private static final Map<UUID, Estado> ESTADOS = new HashMap<>();

	private Recorrido() {
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static Estado estado(ServerPlayer j) {
		return ESTADOS.computeIfAbsent(j.getUUID(), k -> new Estado());
	}

	// --- Los sellos -----------------------------------------------------------------------------------------------

	static boolean tiene(UUID id, Sello s) {
		return Parcelas.cuenta(id).sellos.containsKey(s.clave());
	}

	static int van(UUID id) {
		return Parcelas.cuenta(id).sellos.size();
	}

	static boolean completo(UUID id) {
		return van(id) >= TODOS;
	}

	static void hecho(ServerPlayer j, Sello s) {
		hecho(j, s, c -> {
		});
	}

	/** Ha hecho ese plan: recibe el sello y lo que vale, una sola vez. @param ademas lo que se guarda en el mismo cambio */
	static void hecho(ServerPlayer j, Sello s, Consumer<Parcelas.Cuenta> ademas) {
		UUID id = j.getUUID();
		if (!Parcelas.cuenta(id).recorrido || tiene(id, s)) {
			return;
		}
		boolean ultimo = van(id) + 1 >= TODOS;
		Parcelas.cambiar(id, c -> {
			c.sellos.put(s.clave(), Economia.hoy());
			c.pasaporteVisto = 0;
			c.monedas += PAGA;
			Parcelas.anotar(MOTIVO, PAGA);
			c.fichas += s == Sello.CONSTRUIR ? 1 : 0;
			if (ultimo) {
				c.titulos.add(DE_LA_CASA.clave());
			}
			ademas.accept(c);
		});
		Estado e = estado(j);
		e.luego.remove(s);
		e.invita = ahora() + TRAS_SELLO;
		callar(j);
		if (e.guia == s) {
			e.guia = null;
		}
		if (Notificaciones.quiere(j, Notificaciones.Tipo.LUGARES)) {
			contar(j, s, ultimo);
		}
		// Ya está en su parcela: el siguiente es ahí mismo.
		if (s == Sello.PARCELA && e.guia == null && !tiene(id, Sello.CONSTRUIR)) {
			senalar(j, Sello.CONSTRUIR);
		}
	}

	private static void contar(ServerPlayer j, Sello s, boolean ultimo) {
		int van = van(j.getUUID());
		Misiones.sonar(j, ultimo ? SoundEvents.PLAYER_LEVELUP : SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, ultimo ? 0.7F : 0.35F, ultimo ? 1 : 1.35F);
		String dice = s == Sello.TROMPETA ? "Tienes ¤" + Trompeta.DESCUENTO + " de descuento en Musicalvos." : s == Sello.CONSTRUIR ? "Tienes una tirada gratis en la Calvomática."
			: ultimo ? "Era el último que te faltaba." : TODOS - van == 1 ? "Un sello más. Solo te queda uno." : "Un sello más. Te quedan " + CIFRAS[TODOS - van] + ".";
		String titulo = "Ya puedes llevar el título «" + DE_LA_CASA.nombre() + "».";
		if (Peticiones.avisar(j, new AvisoPayload(SERIE + s.clave(), s.figura, TITULO + " · " + van + " de " + TODOS, s.rotulo(), "+¤" + PAGA, dice, AVISO))) {
			if (ultimo) {
				Peticiones.avisar(j, new AvisoPayload(SERIE + "todos", "pasaporte_oro", TITULO + " · " + van + " de " + TODOS, "Pasaporte completo", "Título", titulo, AVISO));
			}
			return;
		}
		Item dibujo = s.icono.contains(":") ? Items.FILLED_MAP : BuiltInRegistries.ITEM.getOptional(Identifier.parse(s.icono)).orElse(Items.FILLED_MAP);
		LogroDeSerie.mostrar(j, new ItemStack(dibujo), "Sello: " + s.nombre);
		MutableComponent t = Texto.aviso("&aSello " + van + " de " + TODOS + ", " + s.largo + ": &e+¤" + PAGA + "&f. " + dice + " ");
		j.sendSystemMessage(ultimo
			? t.append(Texto.de("&a&lHas completado tu pasaporte. &f" + titulo + " ")).append(Texto.boton("&a[Ver los títulos]", "/perfil titulos", "&7Elige el que llevas"))
			: t.append(Texto.boton("&b[Ver el pasaporte]", "/pasaporte", "&7Elige el siguiente")));
	}

	/** El siguiente que se le propone: el primero que le falta y puede hacer ahora, o null. */
	private static Sello siguiente(ServerPlayer j, Set<Sello> menos) {
		for (Sello s : Sello.values()) {
			if (!tiene(j.getUUID(), s) && !menos.contains(s) && puede(j, s)) {
				return s;
			}
		}
		return null;
	}

	/** Si ahora mismo puede hacerlo sin gastar nada. */
	private static boolean puede(ServerPlayer j, Sello s) {
		UUID id = j.getUUID();
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return switch (s) {
			case CONSTRUIR -> !Parcelas.de(id).isEmpty();
			case CALVOMATICA -> c.fichas > 0;
			case VECINO -> Misiones.activa(id) == null;
			case CASINO -> c.suerteGratis < Economia.hoy();
			case SEGUNDO -> c.primero < Economia.hoy() && Economia.pendiente(id);
			default -> true;
		};
	}

	// --- Quién lo tiene ---------------------------------------------------------------------------------------------

	/** Al entrar. La primera vez con el pasaporte, a quien ya jugaba se le marca lo que ya ha hecho, sin pagarlo. */
	static void entrar(ServerPlayer j) {
		UUID id = j.getUUID();
		if (!Parcelas.cuenta(id).recorrido) {
			boolean estrena = Seguimiento.estrena(j), conoceAIvy = (Parcelas.cuenta(id).guia & 1) != 0;
			Set<Sello> ya = estrena ? EnumSet.noneOf(Sello.class) : hechos(j);
			if (estrena && conoceAIvy) { // Estaba a medias con los primeros pasos de antes.
				ya.add(Sello.IVY);
			}
			Parcelas.cambiar(id, c -> {
				c.recorrido = true;
				ya.forEach(s -> c.sellos.put(s.clave(), 0L));
				c.guia = estrena && !conoceAIvy ? Seguimiento.ESTRENO : 0;
				if (!estrena) { // A quien ya conoce esto no se le invita: lo tiene en «Mi perfil».
					c.diasCallado = DIAS;
				}
				if (c.sellos.size() >= TODOS) {
					c.titulos.add(DE_LA_CASA.clave());
				}
			});
		}
		Estado e = new Estado();
		e.invita = ahora() + AL_ENTRAR;
		ESTADOS.put(id, e);
	}

	private static Set<Sello> hechos(ServerPlayer j) {
		UUID id = j.getUUID();
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		boolean parcela = !Parcelas.de(id).isEmpty();
		Map<Sello, Boolean> l = Map.of(
			Sello.IVY, c.dia > 0, Sello.PARCELA, parcela, Sello.CONSTRUIR, parcela, Sello.CALVOMATICA, !c.sinOroDe.isEmpty() || c.sinOro > 0 || !c.auras.isEmpty() || c.vales > 0,
			Sello.VECINO, !c.capitulos.isEmpty(), Sello.FIESTA, !c.baile.isEmpty() || c.diaFotos > 0, Sello.CASINO, c.suerteGratis > 0, Sello.PARTIDA, c.hechos.getOrDefault("juegos", 0) > 0,
			Sello.MERCADO, c.hechos.getOrDefault("ventas", 0) > 0, Sello.SEGUNDO, c.dia > c.primero && c.dia > 0
		);
		Set<Sello> ya = EnumSet.noneOf(Sello.class);
		l.forEach((s, si) -> {
			if (si) {
				ya.add(s);
			}
		});
		if (conCasa(j)) {
			ya.add(Sello.SALVAJE);
		}
		return ya;
	}

	/** Si ha guardado algún sitio fuera de la ciudad. */
	private static boolean conCasa(ServerPlayer j) {
		return Casas.de(j.getUUID()).stream().anyMatch(l -> l.mundo() != Level.OVERWORLD || !Plano.enCiudad((int) Math.floor(l.x()), (int) Math.floor(l.z())));
	}

	public static void salir(UUID id) {
		ESTADOS.remove(id);
		Trompeta.salir(id);
		Presentacion.salir(id);
	}

	/** Al unir dos cuentas o separarlas, los sellos de una valen en la otra: no se cobran otra vez ni se repite el descuento, que se queda en la de Java. */
	static void unir(UUID bedrock, UUID java) {
		Parcelas.Cuenta a = Parcelas.cuenta(bedrock), b = Parcelas.cuenta(java);
		Map<String, Long> juntos = new HashMap<>(a.sellos);
		b.sellos.forEach((s, dia) -> juntos.merge(s, dia, Math::min));
		boolean dada = a.rebajaDada || b.rebajaDada, gastada = a.rebajaDada && a.rebajaHasta == 0 || b.rebajaDada && b.rebajaHasta == 0;
		long hasta = gastada ? 0 : Math.max(a.rebajaHasta, b.rebajaHasta);
		for (UUID id : List.of(bedrock, java)) {
			Parcelas.cambiar(id, c -> {
				c.sellos.putAll(juntos);
				if (c.sellos.containsKey(Sello.IVY.clave())) {
					c.guia &= ~Seguimiento.ESTRENO; // Ya la conoce desde la otra.
				}
				c.rebajaDada = dada;
				c.rebajaHasta = id.equals(java) || hasta == 0 ? hasta : Trompeta.EN_LA_OTRA;
				if (c.sellos.size() >= TODOS) {
					c.titulos.add(DE_LA_CASA.clave());
				}
			});
		}
	}

	// --- Lo que se mira cada segundo --------------------------------------------------------------------------------

	public static void registrar() {
		Trompeta.registrar();
		if (FabricLoader.getInstance().isModLoaded("emotecraft")) {
			Gestos.alBailar(j -> hecho(j, Sello.FIESTA));
		}
	}

	/** Cada segundo, con quien ya ha entrado y no está en una partida. */
	static void tick(ServerPlayer j) {
		UUID id = j.getUUID();
		if (completo(id) || !Parcelas.cuenta(id).recorrido) {
			return;
		}
		if (!tiene(id, Sello.PARCELA) && !Parcelas.de(id).isEmpty()) {
			hecho(j, Sello.PARCELA);
		}
		if (!tiene(id, Sello.SALVAJE) && !Proteccion.ciudad(j) && conCasa(j)) {
			hecho(j, Sello.SALVAJE);
		}
		invitar(j);
	}

	/** Ha colocado un bloque: cuenta si es en su parcela. */
	public static void puesto(ServerPlayer j, ServerLevel nivel, BlockPos pos) {
		UUID id = j.getUUID();
		if (nivel.dimension() != Level.OVERWORLD || tiene(id, Sello.CONSTRUIR)) {
			return;
		}
		Plano.Parcela p = Plano.parcelaEn(pos.getX(), pos.getZ());
		if (p != null && Parcelas.de(id).contains(p) && ++estado(j).bloques >= BLOQUES) {
			hecho(j, Sello.CONSTRUIR);
		}
	}

	/** El clic en un vecino con la trompeta en la mano. @return si se la ha tocado */
	public static boolean toca(ServerPlayer j, String vecino) {
		return Trompeta.toca(j, vecino);
	}

	/** El clic en un vecino. @return si ya está atendido */
	public static boolean hablar(ServerPlayer j, String vecino) {
		return Trompeta.hablar(j, vecino);
	}

	/** Si se le está guiando a pedir una misión. */
	public static boolean buscaMision(ServerPlayer j) {
		return sigue(j, Sello.VECINO);
	}

	// --- Las invitaciones ---------------------------------------------------------------------------------------------

	/** Si hoy ya ha dicho bastantes veces que no, o lleva varios días diciéndolo. */
	private static boolean calla(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.diasCallado >= DIAS || c.diaRechazo == Economia.hoy() && c.rechazos >= RECHAZOS;
	}

	/** Retira la invitación que tenga a la vista: ha empezado otra cosa. */
	static void callar(ServerPlayer j) {
		Peticiones.quitar(j, TARJETA);
	}

	private static void invitar(ServerPlayer j) {
		UUID id = j.getUUID();
		if (Combate.enCombate(j) || !Proteccion.ciudad(j)) {
			callar(j);
			return;
		}
		Estado e = estado(j);
		if (ahora() < e.invita || e.guia != null || calla(id) || Seguimiento.estrena(j) || !Notificaciones.quiere(j, Notificaciones.Tipo.ENTRADA)
			|| Formularios.ocupado(j) || j.containerMenu != j.inventoryMenu || !j.isAlive() || j.isSpectator() || Peticiones.pendiente(j) || Prueba.es(j.getMainHandItem()) || Concierto.tocando(j)) {
			return;
		}
		Sello s = siguiente(j, e.luego);
		if (s == null) {
			return;
		}
		e.invita = ahora() + CADA;
		String si = "pasaporte guiar " + s.clave(), no = "pasaporte luego " + s.clave(), dice = s.invita + " Ganas ¤" + PAGA + ".";
		if (Peticiones.mostrar(j, new PeticionPayload(TARJETA, s.figura, null, TITULO + " · " + van(id) + " de " + TODOS, s.largo, dice, "Guíame", "Ahora no", A_LA_VISTA, A_LA_VISTA), si, no) || Bedrock.es(j)) {
			return;
		}
		j.sendSystemMessage(Texto.aviso("&b" + s.largo + ": &f" + dice.replace("¤" + PAGA, "&e¤" + PAGA + "&f") + " ").append(Texto.boton("&a[Guíame]", "/" + si, "&7Sigue la flecha")).append(" ").append(Texto.boton("&7[Ahora no]", "/" + no, "&7Está en /pasaporte")));
	}

	private static void rechazar(ServerPlayer j, Sello s) {
		Estado e = estado(j);
		e.luego.add(s);
		e.guia = e.guia == s ? null : e.guia;
		Parcelas.cambiar(j.getUUID(), c -> {
			long hoy = Economia.hoy();
			c.rechazos = c.diaRechazo == hoy ? c.rechazos + 1 : 1;
			c.diaRechazo = hoy;
			c.diasCallado += c.rechazos == RECHAZOS ? 1 : 0;
		});
	}

	/** Prefiere ir a su aire: ni flecha ni invitaciones hoy. */
	private static void libre(ServerPlayer j) {
		if (!Seguimiento.estrena(j)) {
			return;
		}
		Parcelas.cambiar(j.getUUID(), c -> {
			c.guia = 0;
			c.rechazos = RECHAZOS;
			c.diaRechazo = Economia.hoy();
			c.diasCallado++;
		});
		j.sendSystemMessage(Texto.aviso("&fLa ciudad es tuya. Tu pasaporte te espera en &e/pasaporte&f."));
	}

	/** Para el tablón de la entrada: lo siguiente, o null si no se le invita. */
	static Perfil.Pendiente pendiente(ServerPlayer j) {
		UUID id = j.getUUID();
		if (!Parcelas.cuenta(id).recorrido || calla(id)) {
			return null;
		}
		Sello s = siguiente(j, Set.of());
		// El regalo ya tiene su propia nota.
		return s == null || s == Sello.SEGUNDO ? null : new Perfil.Pendiente(s.figura, s.nota, "un plan de tu pasaporte");
	}

	/** Si «Mi perfil» lo destaca: hay un plan que se puede hacer ya y hoy no lo ha mirado. */
	static boolean avisa(ServerPlayer j) {
		return pendiente(j) != null && Parcelas.cuenta(j.getUUID()).pasaporteVisto != Economia.hoy();
	}

	/** Lo que dice su fila en «Mi perfil». */
	static String resumen(ServerPlayer j) {
		Sello s = siguiente(j, Set.of());
		if (s == null) {
			s = primero(j.getUUID());
		}
		return "Siguiente: " + s.largo.substring(0, 1).toLowerCase() + s.largo.substring(1);
	}

	/** El primero que falta, se pueda hacer ahora o no. */
	private static Sello primero(UUID id) {
		for (Sello s : Sello.values()) {
			if (!tiene(id, s)) {
				return s;
			}
		}
		return Sello.SEGUNDO;
	}

	// --- Guiar --------------------------------------------------------------------------------------------------------

	/** Si está siguiendo el camino a ese sello. */
	static boolean sigue(ServerPlayer j, Sello s) {
		return estado(j).guia == s;
	}

	static void senalar(ServerPlayer j, Sello s) {
		Estado e = estado(j);
		e.guia = s;
		e.hasta = ahora() + GUIA;
		callar(j);
		e.mision = Misiones.activa(j.getUUID());
		Seguimiento.dejar(j);
		Seguimiento.avisar(j);
	}

	/** Ha pedido que se le lleve. Si ya se le estaba guiando a ese, se deja de hacer. */
	private static void guiar(ServerPlayer j, Sello s) {
		UUID id = j.getUUID();
		Estado e = estado(j);
		if (!Parcelas.cuenta(id).recorrido) {
			return;
		}
		if (tiene(id, s)) {
			abrir(j);
			return;
		}
		if (e.guia == s) {
			e.guia = null;
			j.sendSystemMessage(Texto.de("&fYa no se muestra el camino"), true);
			return;
		}
		e.luego.remove(s);
		if (s == Sello.SALVAJE) {
			senalar(j, s);
			j.sendSystemMessage(Texto.aviso("&fFuera de la muralla hay monstruos, y otros jugadores pueden atacarte. Cuando encuentres un sitio que te guste, guárdalo con &e/casa guardar&f. ")
				.append(Texto.boton("&a[Viajar al mundo salvaje]", "/salvaje", "&7Un lugar aleatorio")));
			return;
		}
		if (s == Sello.SEGUNDO && !puede(j, s)) {
			j.sendSystemMessage(Texto.aviso("&fIvy tendrá otro regalo para ti mañana."));
			return;
		}
		if (s == Sello.CONSTRUIR && !puede(j, s)) {
			s = Sello.PARCELA;
		}
		if (!Viajes.enCasa(j)) {
			return;
		}
		senalar(j, s);
		switch (s) {
			case PARCELA -> Ventanas.libres(j);
			case CONSTRUIR -> {
				if (Parcelas.de(id).stream().noneMatch(p -> Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) == p)) {
					Comandos.miParcela(j);
				}
			}
			case PARTIDA -> MenuJuegos.abrir(j);
			default -> {
			}
		}
	}

	/** La línea de arriba mientras se le guía, o null. */
	static Seguimiento.Meta linea(ServerPlayer j) {
		Estado e = ESTADOS.get(j.getUUID());
		if (e == null || e.guia == null) {
			return null;
		}
		UUID id = j.getUUID();
		Sello s = e.guia;
		if (tiene(id, s) || ahora() > e.hasta || cambia(id, e)) {
			e.guia = null;
			return null;
		}
		boolean ciudad = Proteccion.ciudad(j);
		if (s == Sello.SALVAJE) {
			return meta(s, ciudad ? "Viaja al mundo salvaje con &e/salvaje" : "Guarda un sitio que te guste con &e/casa guardar", null, Indicacion.PUNTO, 1);
		}
		if (!ciudad) {
			return null;
		}
		return switch (s) {
			case IVY -> meta(s, "Habla con Ivy y recoge tu regalo", Lugares.quien("ivy"), "ivy", 1);
			case PARCELA -> meta(s, "Elige tu parcela gratuita con &e/parcela", null, Indicacion.PUNTO, 1);
			case CONSTRUIR -> {
				Vec3 baul = Parcelas.de(id).stream().findFirst().map(Plano.Parcela::baul).map(Vec3::atCenterOf).orElse(null);
				yield Obra.activa(j) || e.bloques > 0 ? meta(s, "Coloca bloques en tu parcela &e" + e.bloques + " de " + BLOQUES, null, Indicacion.PUNTO, e.bloques / (float) BLOQUES)
					: meta(s, "Abre el baúl morado de tu parcela", baul, "baul", 1);
			}
			case TROMPETA -> meta(s, Parcelas.cuenta(id).trompeta == Trompeta.LOS_DOS ? "Vuelve con Lola a Musicalvos" : "Habla con Lola en Musicalvos", Lugares.quien(Instrumentos.QUIEN), Indicacion.tienda(Instrumentos.QUIEN), 1);
			case CALVOMATICA -> a(j, s, puede(j, s) ? "Usa tu tirada gratis en la Calvomática" : "Prueba la Calvomática", "calvomatica");
			case VECINO -> {
				String v = Misiones.vecinos().stream().filter(q -> Misiones.estado(j, q) == Misiones.Estado.DISPONIBLE && Lugares.quien(q) != null)
					.min(Comparator.comparingDouble(q -> Lugares.quien(q).distanceToSqr(j.position()))).orElse(null);
				yield v == null ? meta(s, "Hoy no quedan misiones. Vuelve mañana", null, Indicacion.PUNTO, 1) : meta(s, "Pide una misión a &e" + Misiones.corto(v), Lugares.quien(v), Indicacion.vecino(v), 1);
			}
			case FIESTA -> a(j, s, "Baila en La Pista o usa el fotomatón", Fiesta.CLAVE);
			case CASINO -> casino(j, s);
			case PARTIDA -> meta(s, "Apúntate a una partida con &e/juegos", null, Indicacion.PUNTO, 1);
			case MERCADO -> meta(s, "Vende un recurso a Candela en el Mercado", Lugares.quien("candela"), "mercado", 1);
			default -> meta(s, "Recoge el regalo que te guarda Ivy", Lugares.quien("ivy"), "ivy", 1);
		};
	}

	/** Si ha empezado otra misión después de pedir la guía. */
	private static boolean cambia(UUID id, Estado e) {
		String ahora = Misiones.activa(id);
		return ahora != null && !ahora.equals(e.mision);
	}

	/** Lo que se enseña a quien acaba de llegar y aún no la conoce. */
	static Seguimiento.Meta saludo() {
		return new Seguimiento.Meta(CLAVE + "saludo", "&b" + TITULO + " &8· &fHabla con Ivy y recoge tu regalo", Lugares.quien("ivy"), "ivy", 1, BossEvent.BossBarColor.WHITE, true);
	}

	private static Seguimiento.Meta meta(Sello s, String texto, Vec3 sitio, String icono, float lleno) {
		return new Seguimiento.Meta(CLAVE + s.clave() + (sitio == null ? "" : icono), "&b" + TITULO + " &8· &f" + texto, sitio, icono, lleno, BossEvent.BossBarColor.WHITE, sitio != null);
	}

	private static Seguimiento.Meta a(ServerPlayer j, Sello s, String texto, String lugar) {
		Descubre.Rumbo r = Descubre.rumbo(j, lugar);
		return r == null ? null : meta(s, texto, r.sitio(), Indicacion.lugar(lugar), 1);
	}

	/** Está lejos de la plaza: primero, el poste de viaje más cercano. */
	private static Seguimiento.Meta casino(ServerPlayer j, Sello s) {
		JsonObject rueda = Boceto.DATOS.getAsJsonObject("suerte").getAsJsonObject("rueda");
		Vec3 sitio = punto(rueda);
		if (sitio.distanceTo(j.position()) < ANDANDO) {
			return meta(s, puede(j, s) ? "Gira la rueda: tu primera tirada es gratuita" : "Gira la rueda del Casino", sitio, "ruleta", 1);
		}
		Vec3 poste = null;
		for (JsonElement x : Boceto.DATOS.getAsJsonArray("postes")) {
			Vec3 q = punto(x.getAsJsonObject());
			poste = poste == null || q.distanceToSqr(j.position()) < poste.distanceToSqr(j.position()) ? q : poste;
		}
		return meta(s, "Toca el poste de viaje y elige el Casino", poste, "poste", 1);
	}

	private static Vec3 punto(JsonObject o) {
		return new Vec3(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
	}

	// --- La ventana -----------------------------------------------------------------------------------------------------

	static void abrir(ServerPlayer j) {
		UUID id = j.getUUID();
		if (Parcelas.cuenta(id).pasaporteVisto != Economia.hoy()) {
			Parcelas.cambiar(id, c -> c.pasaporteVisto = Economia.hoy());
		}
		Sello sigue = siguiente(j, Set.of());
		sigue = sigue == null ? primero(id) : sigue;
		if (Modpack.de(j) == Modpack.Estado.AL_DIA) {
			dibujada(j, sigue);
			return;
		}
		int van = van(id);
		List<ActionButton> botones = new ArrayList<>();
		boolean bedrock = Bedrock.es(j), liso = Modpack.de(j) == Modpack.Estado.NO;
		if (!completo(id) && bedrock) {
			botones.add(Ventanas.principal(boton("compass", "&a&lSiguiente: " + sigue.nombre, "&7Sigue la flecha", 220, orden("/pasaporte guiar " + sigue.clave()))));
		}
		for (Sello s : Sello.values()) {
			boolean ya = tiene(id, s);
			ActionButton b = boton(s.icono, (ya ? liso ? "&a" : "&a✔ " : s == sigue ? "&e&l" : "&f") + s.nombre, "&7" + s.que, bedrock ? 150 : 116, orden("/pasaporte guiar " + s.clave()));
			botones.add(bedrock ? b : Ventanas.con(b, "figura=" + s.figura));
		}
		Ventanas.abrir(
			j, "&l" + TITULO, true, DialogAction.CLOSE, List.of(
				Ventanas.texto(completo(id) ? "&fHas completado tu pasaporte. El título «" + DE_LA_CASA.nombre() + "» está en tu colección."
					: "&fDoce planes para conocer la ciudad, en el orden que quieras. Cada sello vale &e¤" + PAGA + "&f. Al completarlo, consigues el título «" + DE_LA_CASA.nombre() + "»."),
				Ventanas.barra(van, TODOS, "&e" + van + " de " + TODOS + " &fsellos" + (completo(id) || bedrock ? "" : " · Siguiente: &e" + sigue.nombre))
			), List.of(), botones, boton("Cerrar", null, 100, null), bedrock ? 2 : 3
		);
	}

	/** Como un cuadernillo (cliente/PasaportePropio). */
	private static void dibujada(ServerPlayer j, Sello sigue) {
		UUID id = j.getUUID();
		Estado e = estado(j);
		List<ActionButton> botones = new ArrayList<>();
		for (Sello s : Sello.values()) {
			Long dia = Parcelas.cuenta(id).sellos.get(s.clave());
			String marca = "sello=" + s.figura + ";largo=" + s.largo + ";premio=¤" + PAGA + (s.premio.isEmpty() ? "" : "|" + s.premio) + (dia != null ? ";fecha=" + fecha(dia) : s == sigue ? ";siguiente" : "") + (e.guia == s ? ";guiado" : "");
			botones.add(Ventanas.con(boton(s.nombre, "&7" + s.que, 100, orden("/pasaporte guiar " + s.clave())), marca));
		}
		botones.add(Ventanas.con(boton("Guíame", null, 100, orden("/pasaporte")), "guia"));
		String pie = completo(id) ? "Título conseguido: «" + DE_LA_CASA.nombre() + "»" : "Al completarlo, el título «" + DE_LA_CASA.nombre() + "»";
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&l" + TITULO), "v=1;figura=" + FIGURA + ";pasaporte=" + j.getGameProfile().name() + " · " + pie), true, DialogAction.CLOSE, List.of(), List.of(), botones, boton("Cerrar", null, 100, null), 3
		);
	}

	/** «31 DIC». Los de antes de que hubiera pasaporte no tienen día. */
	private static String fecha(long dia) {
		if (dia == 0) {
			return "HECHO";
		}
		LocalDate d = LocalDate.ofEpochDay(dia);
		return d.getDayOfMonth() + " " + MESES[d.getMonthValue() - 1];
	}

	// --- Las órdenes ------------------------------------------------------------------------------------------------------

	static void ordenes(CommandDispatcher<CommandSourceStack> d) {
		var raiz = Commands.literal("pasaporte").executes(c -> Comandos.con(c, (j, x) -> abrir(j)))
			.then(Commands.literal("libre").executes(c -> Comandos.con(c, (j, x) -> libre(j))))
			.then(Commands.literal("trompeta").executes(c -> Comandos.con(c, (j, x) -> Trompeta.aceptar(j))))
			.then(Commands.literal("dejar").executes(c -> Comandos.con(c, (j, x) -> Trompeta.dejar(j))));
		var guiar = Commands.literal("guiar");
		var luego = Commands.literal("luego");
		for (Sello s : Sello.values()) {
			guiar.then(Commands.literal(s.clave()).executes(c -> Comandos.con(c, (j, x) -> guiar(j, s))));
			luego.then(Commands.literal(s.clave()).executes(c -> Comandos.con(c, (j, x) -> rechazar(j, s))));
		}
		d.register(raiz.then(guiar).then(luego));
	}
}
