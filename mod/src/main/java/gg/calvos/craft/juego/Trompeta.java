package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.phys.Vec3;

/**
 * El encargo de Lola, uno de los sellos del {@link Recorrido}: presta su trompeta unos minutos ({@link Prueba#prestar}), se toca delante de Vito y de Gus, y se le devuelve.
 * A cambio hace un descuento, una sola vez, en un instrumento ({@link Bazar#precioPara}). Quien ya tiene una trompeta usa la suya, sin reloj.
 * Desde que se acepta hasta que se termina o se deja, Lola no vende instrumentos ({@link #cierra}).
 */
public final class Trompeta {
	static final int DESCUENTO = 300;
	/** Desde qué precio se aplica, y lo que descuenta como mucho, en tanto por ciento. */
	static final int DESDE = 1000, PARTE = 30;
	private static final int DIAS = 7;
	/** En lugar de la fecha, cuando el descuento sin usar se ha quedado en la otra cuenta unida. Gastado, es 0. */
	static final long EN_LA_OTRA = -1;
	private static final String INSTRUMENTO = "trompeta";
	private static final int DURA = 4 * 60;
	/** Con cuántas notas se da por enterado cada vecino, y desde dónde la oye. */
	private static final int NOTAS = 3;
	private static final double OYE = 6;
	/** Tics en los que, tras la última nota, el clic sigue sonando en vez de abrir su tienda: quien toca no para en seco. */
	private static final int BIS = 80;
	/** Delante de la clave de la línea de arriba mientras falte alguien por oírla, y lo que lleva esa línea para que el modpack lo sepa (cliente/Solista). */
	static final String TOCA = Recorrido.CLAVE + "toca";
	public static final String MARCA = "toca";
	/** Los préstamos de cada día, y lo que se espera entre uno y otro. */
	private static final int AL_DIA = 5, ENTRE = 60 * 20;
	/** La calle que rodea los tres locales también vale. */
	private static final double CALLE = 14;
	private static final List<String> LOCALES = List.of(Instrumentos.LOCAL, "PIZZA CALVA", "EL BAZAR");
	private static final double JUNTO = 8;

	/** A quién hay que tocársela, por el bit que ocupa en {@link Parcelas.Cuenta#trompeta}. */
	private enum Oyente {
		VITO("vito", "Vito", "Pizza Calva", "¡Mamma mia! Se me ha cortado la mozzarella. Otra nota así y cierro. Bueno, venga, otra.", "¿La traes de paseo o la vas a tocar? Venga, sopla."),
		GUS("gus", "Gus", "el Bazar", "Eso no es un si bemol. Eso es un pato con ansiedad. Me lo quedo para el estribillo.", "Mucho mirarla y poco soplarla. Dale.");

		final String id, nombre, donde, dice, espera;

		Oyente(String id, String nombre, String donde, String dice, String espera) {
			this.id = id;
			this.nombre = nombre;
			this.donde = donde;
			this.dice = dice;
			this.espera = espera;
		}

		int bit() {
			return 1 << this.ordinal();
		}
	}

	static final int LOS_DOS = (1 << Oyente.values().length) - 1;

	/** @param hasta cuándo acaba el préstamo; 0 si usa la suya */
	private static final class Encargo {
		final int hasta;
		Oyente ante;
		int notas, acabo;

		Encargo(int hasta) {
			this.hasta = hasta;
		}
	}

	private static final Map<UUID, Encargo> ENCARGOS = new HashMap<>();
	/** Cuándo se la prestó por última vez. No se borra al salir. */
	private static final Map<UUID, Integer> ULTIMO = new HashMap<>();

	private Trompeta() {
	}

	static void registrar() {
		Concierto.alTocar(Vecinos::suena);
		Concierto.alTocar(Trompeta::nota);
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	private static boolean hecho(ServerPlayer j) {
		return Recorrido.tiene(j.getUUID(), Recorrido.Sello.TROMPETA) || !Parcelas.cuenta(j.getUUID()).recorrido;
	}

	private static boolean suya(ServerPlayer j) {
		return Feria.tiene(j.getUUID(), Feria.de(INSTRUMENTO));
	}

	private static boolean faltaDe(ServerPlayer j, Oyente o) {
		return (Parcelas.cuenta(j.getUUID()).trompeta & o.bit()) == 0;
	}

	static void salir(UUID id) {
		ENCARGOS.remove(id);
	}

	// --- Hablar con ellos ---------------------------------------------------------------------------------------------

	/** El clic en un vecino. @return si ya está atendido; si no, que siga como siempre */
	static boolean hablar(ServerPlayer j, String vecino) {
		if (hecho(j) || Juegos.juega(j)) {
			return false;
		}
		Encargo e = ENCARGOS.get(j.getUUID());
		if (vecino.equals(Instrumentos.QUIEN)) {
			if (Parcelas.cuenta(j.getUUID()).trompeta == LOS_DOS) {
				vuelta(j);
				return true;
			}
			if (Parcelas.cuenta(j.getUUID()).conLola) {
				pendiente(j);
				return true;
			}
			if (!Recorrido.sigue(j, Recorrido.Sello.TROMPETA) && Fiestas.primero(j, vecino)) {
				return false;
			}
			propone(j); // Siempre, hasta que lo acepte: cerrar la ventana no es decir que no, y desde ella se va también a la tienda.
			return true;
		}
		for (Oyente o : Oyente.values()) {
			if (o.id.equals(vecino) && e != null && e.hasta > 0 && faltaDe(j, o)) {
				Vecinos.decir(j, vecino, o.espera);
				return true;
			}
		}
		return false;
	}

	/** El clic en ese vecino o en su mostrador con la trompeta en la mano, o en Lola mientras se prueba un instrumento: es una nota más, y no una visita a su tienda. @return si la ha tocado */
	static boolean toca(ServerPlayer j, String vecino) {
		if (vecino.equals(Instrumentos.QUIEN)) {
			return Prueba.toca(j);
		}
		Encargo e = ENCARGOS.get(j.getUUID());
		if (e == null) {
			return false;
		}
		for (Oyente o : Oyente.values()) {
			if (o.id.equals(vecino)) {
				return (faltaDe(j, o) || e.ante == o && ahora() - e.acabo < BIS) && Feria.toca(j, INSTRUMENTO);
			}
		}
		return false;
	}

	/** El clic en el mostrador de una tienda: vale lo mismo que en quien la atiende. @return si ya está atendido */
	static boolean mostrador(ServerPlayer j, String puesto) {
		return switch (puesto) {
			case Instrumentos.CLAVE -> toca(j, Instrumentos.QUIEN) || Sesion.iniciada(j) && hablar(j, Instrumentos.QUIEN);
			case Comida.CLAVE -> toca(j, Comida.QUIEN);
			case Bazar.CLAVE -> toca(j, Bazar.QUIEN);
			default -> false;
		};
	}

	/** Con su encargo a medias no abre la tienda: le dice qué falta. Por ahí pasan el clic, las órdenes y los menús. @return si está cerrada para él */
	static boolean cierra(ServerPlayer j) {
		if (!aMedias(j)) {
			return false;
		}
		if (Parcelas.cuenta(j.getUUID()).trompeta == LOS_DOS) {
			j.sendSystemMessage(Texto.aviso("&fHabla con Lola y termina su encargo antes de comprar."));
			Recorrido.senalar(j, Recorrido.Sello.TROMPETA);
		} else {
			pendiente(j);
		}
		return true;
	}

	static boolean aMedias(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).conLola && !hecho(j);
	}

	/** Lo que falta del encargo aceptado, con la forma de seguir y la de dejarlo. */
	private static void pendiente(ServerPlayer j) {
		boolean suya = suya(j), lleva = ENCARGOS.containsKey(j.getUUID());
		List<String> falta = new ArrayList<>();
		for (Oyente o : Oyente.values()) {
			falta.add(faltaDe(j, o) ? "Tócala delante de &e" + o.nombre + "&f, en " + o.donde + "." : "&a✔ &7" + o.nombre + " ya te ha oído.");
		}
		falta.add(suya ? "Vuelve aquí a contármelo." : "Devuélvemela aquí.");
		List<ActionButton> botones = new ArrayList<>();
		if (!lleva) {
			botones.add(Ventanas.principal(Ventanas.boton("calvoscraft:arma/trompeta", suya ? "&a&lSeguir con el encargo" : "&a&lPedir la trompeta", suya ? null : "&7Te la presta cuatro minutos", 220, Ventanas.orden("/pasaporte trompeta"))));
		}
		botones.add(Ventanas.discreto(Ventanas.boton("Dejar el encargo", "&7Podrás comprar y retomarlo cuando quieras", 220, Ventanas.orden("/pasaporte dejar"))));
		Ventanas.abrir(j, "&l" + Vecinos.nombre(Instrumentos.QUIEN), true, DialogAction.CLOSE, List.of(
			Ventanas.texto("&f«Tú y yo teníamos un trato. Hasta que no lo cumplas, aquí no se vende ni una pandereta.»"),
			Novedades.apartado("calvoscraft:arma/trompeta;fondo=lola", "Lo que te falta", falta)
		), List.of(), botones, Ventanas.boton(lleva ? "Seguir tocando" : "Cerrar", null, 100, null), 1);
	}

	/** Ha pulsado «Dejar el encargo»: conserva a quién se la ha tocado, por si lo retoma. */
	static void dejar(ServerPlayer j) {
		if (!aMedias(j)) {
			return;
		}
		Prueba.recoger(j);
		ENCARGOS.remove(j.getUUID());
		Parcelas.cambiar(j.getUUID(), c -> c.conLola = false);
		Seguimiento.avisar(j);
		j.sendSystemMessage(Texto.aviso("&fHas dejado el encargo de Lola. Ya puedes comprar en Musicalvos. Si quieres retomarlo, habla con ella."));
	}

	private static void propone(ServerPlayer j) {
		boolean suya = suya(j);
		List<DialogBody> cuerpo = List.of(
			Ventanas.texto(suya ? "&f«Tú ya tienes trompeta y yo tengo dos vecinos demasiado tranquilos. Vamos a entendernos.»"
				: "&f«Tengo una trompeta muerta de risa en la estantería y tú tienes pinta de querer molestar a alguien. Vamos a entendernos.»"),
			Novedades.apartado("calvoscraft:arma/trompeta;fondo=lola", suya ? "Toca tu trompeta" : "Te la presto cuatro minutos", List.of("Tócala delante de &eVito&f, en Pizza Calva.", "Tócala delante de &eGus&f, en el Bazar.", suya ? "Vuelve aquí a contármelo." : "Devuélvemela aquí.")),
			Novedades.apartado("calvoscraft:premio_monedas", "A la vuelta", List.of("Un sello para tu pasaporte y &e¤" + Recorrido.PAGA + "&f.", "&e¤" + DESCUENTO + " de descuento &fen un instrumento, desde ¤" + DESDE + "."))
		);
		List<ActionButton> botones = List.of(
			Ventanas.principal(Ventanas.boton("calvoscraft:arma/trompeta", suya ? "&a&lAceptar el encargo" : "&a&lAceptar la trompeta", Bedrock.es(j) ? "&7Tenla en la mano y úsala para tocar" : "&7Mantén el clic derecho para tocar", 220, Ventanas.orden("/pasaporte trompeta"))),
			Ventanas.boton("calvoscraft:arma/electrica", "Ver los instrumentos", "&7Puedes probarlos antes de comprar", 220, Ventanas.orden("/instrumentos"))
		);
		Ventanas.abrir(j, "&l" + Vecinos.nombre(Instrumentos.QUIEN), true, DialogAction.CLOSE, cuerpo, List.of(), botones, Ventanas.boton("Ahora no", null, 100, null), 1);
	}

	/** Ha pulsado «Aceptar la trompeta». */
	static void aceptar(ServerPlayer j) {
		UUID id = j.getUUID();
		Vec3 lola = Lugares.quien(Instrumentos.QUIEN);
		if (hecho(j) || ENCARGOS.containsKey(id) || Parcelas.cuenta(id).trompeta == LOS_DOS || lola == null || !Proteccion.ciudad(j) || lola.distanceTo(j.position()) > JUNTO) {
			return;
		}
		if (!suya(j)) {
			String pega = prestar(j);
			if (pega != null) {
				j.sendSystemMessage(Texto.aviso("&f" + pega));
				return;
			}
		} else {
			ENCARGOS.put(id, new Encargo(0));
		}
		Parcelas.cambiar(id, c -> c.conLola = true);
		Recorrido.senalar(j, Recorrido.Sello.TROMPETA);
		Misiones.sonar(j, SoundEvents.VILLAGER_YES, 0.5F, 1.2F);
	}

	/** @return por qué no puede, o null si ya la tiene en la mano */
	private static String prestar(ServerPlayer j) {
		UUID id = j.getUUID();
		long hoy = Economia.hoy();
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		if (c.diaPrestamo == hoy && c.prestamos >= AL_DIA) {
			return "Lola ya te la ha prestado bastante por hoy. Vuelve mañana.";
		}
		int falta = ULTIMO.getOrDefault(id, -ENTRE) + ENTRE - ahora();
		if (falta > 0) {
			return "Lola está limpiando la boquilla. Vuelve a pedírsela en &e" + (falta + 19) / 20 + " s&f.";
		}
		String pega = Prueba.prestar(j, INSTRUMENTO, DURA, Trompeta::enElBarrio, Trompeta::fin);
		if (pega != null) {
			return pega;
		}
		ENCARGOS.put(id, new Encargo(ahora() + DURA * 20));
		ULTIMO.put(id, ahora());
		Parcelas.cambiar(id, x -> {
			x.prestamos = x.diaPrestamo == hoy ? x.prestamos + 1 : 1;
			x.diaPrestamo = hoy;
		});
		return null;
	}

	private static boolean enElBarrio(ServerPlayer j) {
		return Proteccion.ciudad(j) && LOCALES.stream().anyMatch(l -> {
			Vec3 p = Lugares.cerca(j, l);
			return Math.hypot(p.x - j.getX(), p.z - j.getZ()) < CALLE;
		});
	}

	/** Ha vuelto sola a la tienda. */
	private static void fin(ServerPlayer j, Prueba.Fin motivo) {
		ENCARGOS.remove(j.getUUID());
		if (motivo == Prueba.Fin.SALIDA) {
			return;
		}
		boolean listo = Parcelas.cuenta(j.getUUID()).trompeta == LOS_DOS;
		String que = motivo == Prueba.Fin.TIEMPO ? "Se ha acabado el tiempo" : motivo == Prueba.Fin.ZONA ? "Te has alejado del barrio" : "La trompeta ha vuelto a la tienda";
		MutableComponent t = Texto.aviso("&f" + que + (motivo == Prueba.Fin.TIEMPO || motivo == Prueba.Fin.ZONA ? " y la trompeta ha vuelto con Lola. " : ". "));
		j.sendSystemMessage(listo ? t.append(Texto.de("&fHabla con ella y recoge tu sello.")) : t.append(Texto.de("&fPuedes pedírsela otra vez.")));
	}

	// --- Tocar --------------------------------------------------------------------------------------------------------------

	private static void nota(ServerPlayer j, String clave) {
		Encargo e = INSTRUMENTO.equals(clave) ? ENCARGOS.get(j.getUUID()) : null;
		if (e == null || hecho(j)) {
			return;
		}
		for (Oyente o : Oyente.values()) {
			Vec3 p = Lugares.quien(o.id);
			if (p == null || !faltaDe(j, o) || !Proteccion.ciudad(j) || p.distanceTo(j.position()) > OYE) {
				continue;
			}
			e.notas = e.ante == o ? e.notas + 1 : 1;
			e.ante = o;
			if (e.notas >= NOTAS) {
				e.acabo = ahora();
				Parcelas.cambiar(j.getUUID(), c -> c.trompeta |= o.bit());
				Vecinos.decir(j, o.id, o.dice, o == Oyente.VITO ? "palma" : "encoge");
				Misiones.sonar(j, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 1.2F);
			}
			return;
		}
	}

	/** La línea de arriba mientras dura el encargo, o null. */
	static Seguimiento.Meta linea(ServerPlayer j) {
		Encargo e = ENCARGOS.get(j.getUUID());
		if (e == null || hecho(j) || !Proteccion.ciudad(j)) {
			return null;
		}
		String clave = Recorrido.CLAVE + "encargo", a = Instrumentos.QUIEN, texto = e.hasta == 0 ? "Vuelve con Lola" : "Devuélvesela a Lola";
		for (Oyente o : Oyente.values()) {
			if (faltaDe(j, o)) {
				a = o.id;
				clave = TOCA;
				texto = "Tócasela a " + o.nombre + (e.ante == o && e.notas > 0 ? " &e" + e.notas + " de " + NOTAS : "");
				break;
			}
		}
		int quedan = Math.max(0, (e.hasta - ahora() + 19) / 20);
		String reloj = e.hasta == 0 ? "" : (quedan <= 30 ? " &c" : " &e") + quedan / 60 + ":" + (quedan % 60 < 10 ? "0" : "") + quedan % 60;
		return new Seguimiento.Meta(clave + a, "&eLa trompeta de Lola &8· &f" + texto + reloj, Lugares.quien(a), Indicacion.tienda(a), e.hasta == 0 ? 1 : quedan / (float) DURA,
			e.hasta > 0 && quedan <= 30 ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW, true);
	}

	// --- Devolverla ---------------------------------------------------------------------------------------------------------

	private static void vuelta(ServerPlayer j) {
		Prueba.recoger(j);
		ENCARGOS.remove(j.getUUID());
		long hasta = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(DIAS);
		Recorrido.hecho(j, Recorrido.Sello.TROMPETA, c -> {
			c.conLola = false;
			c.rebajaHasta = c.rebajaDada ? c.rebajaHasta : hasta;
			c.rebajaDada = true;
		});
		Vecinos.hacer(j, Instrumentos.QUIEN, "celebra");
		boolean suya = suya(j);
		List<String> como = new ArrayList<>(List.of("Úsalo en cualquier instrumento desde ¤" + DESDE + ".", "Vale una sola vez y dura " + DIAS + " días."));
		if (!suya) {
			como.add(1, "La trompeta se queda en &e¤" + Bazar.precioPara(j.getUUID(), INSTRUMENTO) + "&f.");
		}
		Ventanas.abrir(
			j, "&l" + Vecinos.nombre(Instrumentos.QUIEN), true, DialogAction.CLOSE, List.of(
				Ventanas.texto("&f«Te han oído hasta en la noria. Una señora ha cerrado la ventana y un señor la ha abierto: eso, en la música, es un éxito, joder.»"),
				Novedades.apartado("calvoscraft:arma/trompeta;fondo=lola", "Tu descuento: ¤" + DESCUENTO, como)
			), List.of(), List.of(
				Ventanas.principal(Ventanas.boton("calvoscraft:arma/trompeta", "&a&lVer los instrumentos", "&7Puedes probarlos antes de comprar", 220, Ventanas.orden("/instrumentos"))),
				Ventanas.discreto(Ventanas.boton("Ver mi pasaporte", null, 220, Ventanas.orden("/pasaporte")))
			), Ventanas.boton("Cerrar", null, 100, null), 1
		);
	}

	/** Si tiene el descuento sin usar. */
	static boolean rebaja(UUID id) {
		return Parcelas.cuenta(id).rebajaHasta > System.currentTimeMillis();
	}

	/** Lo que cuesta con el descuento. */
	static int rebajado(int precio) {
		return precio < DESDE ? precio : precio - Math.min(DESCUENTO, precio * PARTE / 100);
	}
}
