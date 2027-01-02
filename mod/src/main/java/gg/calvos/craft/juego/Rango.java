package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.ciudad.Fiera.Especie;
import gg.calvos.craft.juego.Caprichos.Capricho;
import gg.calvos.craft.red.AvisoPayload;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * El rango de vecino: un nivel que sube con las misiones, los lugares y las obras. Cada uno da su título y, algunos, algo más; ninguno da ventaja.
 * Los puntos se calculan con lo que ya guarda la cuenta. Solo se guarda el rango más alto ({@link Parcelas.Cuenta#rango}): así no baja y sus premios se entregan una vez.
 */
public final class Rango {
	static final String TITULO = "Rango de vecino";
	/** Con lo que empiezan las claves de sus títulos. En la cuenta vale cualquiera de ellas: siempre se ve el del rango actual. */
	private static final String CLAVE = "rango";
	/** Lo que vale cada cosa. */
	private static final int CAPITULO = 3, LUGAR = 1, MUNDO = 5, SEMANA = 15, TROFEO = 10, RECADO = 1;
	/** En cada obra, un punto por cada tantas monedas, hasta la aportación que piden sus premios. */
	private static final int MONEDAS = 50, OBRA = Recompensas.MINIMO / MONEDAS;
	private static final int RECADOS = 100;
	/** Desde este rango se cuenta a los demás. */
	private static final int SONADO = 7;
	/** Cada cuántos tics se mira y cuántas veces seguidas tiene que estar tranquilo, para no coincidir con el aviso de lo que le ha hecho subir. */
	private static final int CADA = 100, CALMA = 3;
	private static final int A_LA_VISTA = 160;
	/** Lo que miden los botones de su ventana. Más anchos, los dos de una fila no caben en la que se dibuja sin el modpack. */
	private static final int ANCHO = 190;

	/** La del último rango: no sale en la Calvomática ni se canjea. */
	static final Premios.Aura AURA = new Premios.Aura("estrellas", "Estrellas", Premios.Rareza.CALVA, 0xE6ECFF, 0, "Dos estrellas giran en órbita y dejan su estela.", Auras::estrellas);

	/** @param puntos desde cuántos; @param tiradas las gratis de la Calvomática */
	private record Escalon(Capricho titulo, int puntos, int tiradas, Premios.Aura aura) {
		String nombre() {
			return this.titulo.nombre();
		}

		/** Lo que da además del título, o null. */
		String extra() {
			return this.aura != null ? "el aura «" + this.aura.nombre() + "»" : this.tiradas == 0 ? null : Rango.tiradas(this.tiradas);
		}
	}

	/** Calculados para unas cinco horas por semana: el segundo, la primera semana; el cuarto, al mes; el último, a los tres meses. */
	private static final List<Escalon> ESCALONES = List.of(
		escalon(1, "De paso", 10, 0xC9D3E6, 0, null), escalon(2, "Con llaves propias", 60, 0x8FE0B0, 1, null),
		escalon(3, "Cara conocida", 140, 0x7FD4F5, 0, null), escalon(4, "Con mesa en el bar", 250, 0xFFB98A, 2, null),
		escalon(5, "Gente de confianza", 350, 0xF7A8C8, 0, null), escalon(6, "Voz del barrio", 440, 0xC9A6FF, 3, null),
		escalon(7, "De toda la vida", 520, 0xFFD66E, 0, null), escalon(8, "Patrimonio local", 600, 0xFFF0A8, 0, AURA)
	);

	private static final Map<UUID, Integer> TRANQUILOS = new HashMap<>();

	private Rango() {
	}

	private static Escalon escalon(int n, String nombre, int puntos, int color, int tiradas, Premios.Aura aura) {
		return new Escalon(new Capricho(CLAVE + n, nombre, 0, color), puntos, tiradas, aura);
	}

	private static String tiradas(int n) {
		return n == 1 ? "una tirada gratis" : n + " tiradas gratis";
	}

	// --- Cuánto lleva ---------------------------------------------------------------------------------------

	private static int capitulos(UUID id) {
		return Misiones.vecinos().stream().mapToInt(v -> Misiones.hechos(id, v)).sum() + Serie.hechos(id);
	}

	private static int recados(UUID id) {
		return Math.min(RECADOS, Parcelas.cuenta(id).hechos.getOrDefault("recados", 0));
	}

	private static int obra(UUID id, Monumento m) {
		return Math.min(OBRA, Parcelas.aportado(id, m) / MONEDAS);
	}

	private static int trofeos(UUID id) {
		return Parcelas.cuenta(id).trofeos.size() + (Marcador.corona(id) ? 1 : 0);
	}

	private static int puntos(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return capitulos(id) * CAPITULO + c.lugares.size() * LUGAR + c.mundo.size() * MUNDO + c.semanas * SEMANA + trofeos(id) * TROFEO + recados(id) * RECADO
			+ Arrays.stream(Monumento.values()).mapToInt(m -> obra(id, m)).sum();
	}

	/** El rango que corresponde a esos puntos, de 0 a 8. */
	private static int con(int puntos) {
		return (int) ESCALONES.stream().filter(e -> puntos >= e.puntos).count();
	}

	private static Escalon actual(UUID id) {
		int n = Parcelas.cuenta(id).rango;
		return n == 0 ? null : ESCALONES.get(Math.min(n, ESCALONES.size()) - 1);
	}

	/** El siguiente, o null si ya tiene el último. */
	private static Escalon siguiente(UUID id) {
		int n = Parcelas.cuenta(id).rango;
		return n >= ESCALONES.size() ? null : ESCALONES.get(n);
	}

	/** Su nombre, o null si aún no tiene ninguno. */
	static String nombre(UUID id) {
		Escalon e = actual(id);
		return e == null ? null : e.nombre();
	}

	/** Los puntos que lleva desde su rango y los que hay hasta el siguiente. Con el último, completo. */
	static int[] tramo(UUID id) {
		Escalon e = actual(id), sigue = siguiente(id);
		int desde = e == null ? 0 : e.puntos;
		return sigue == null ? new int[] {1, 1} : new int[] {Math.clamp(puntos(id) - desde, 0, sigue.puntos - desde), sigue.puntos - desde};
	}

	/** Lo que le falta para el siguiente, en una frase. */
	static String falta(UUID id) {
		Escalon sigue = siguiente(id);
		int faltan = sigue == null ? 0 : sigue.puntos - puntos(id);
		return sigue == null ? "Has llegado al último rango" : faltan <= 0 ? "Enseguida subirás de rango" : (faltan == 1 ? "Te falta un punto" : "Te faltan " + faltan + " puntos") + " para «" + sigue.nombre() + "»";
	}

	// --- El título ------------------------------------------------------------------------------------------

	/** Si esa clave es la del título de un rango. */
	static boolean es(String clave) {
		return clave != null && clave.startsWith(CLAVE);
	}

	/** El del rango que tiene ahora, o null. */
	static Capricho titulo(UUID id) {
		Escalon e = actual(id);
		return e == null ? null : e.titulo;
	}

	/** El que enseña «Mi colección» a quien aún no tiene ninguno. */
	static Capricho primero() {
		return ESCALONES.getFirst().titulo;
	}

	// --- Subir ----------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		TRANQUILOS.keySet().removeIf(id -> servidor.getPlayerList().getPlayer(id) == null);
		for (ServerPlayer j : List.copyOf(servidor.getPlayerList().getPlayers())) {
			UUID id = j.getUUID();
			int toca = con(puntos(id));
			if (toca <= Parcelas.cuenta(id).rango || !tranquilo(j)) {
				TRANQUILOS.remove(id);
			} else if (TRANQUILOS.merge(id, 1, Integer::sum) >= CALMA) {
				TRANQUILOS.remove(id);
				subir(j, toca);
			}
		}
	}

	static boolean tranquilo(ServerPlayer j) {
		return Sesion.iniciada(j) && !Bienvenida.ocupada(j) && !Bienvenida.reciente(j) && !Juegos.juega(j) && !Combate.enCombate(j) && !Formularios.ocupado(j);
	}

	/** Le da a la vez el rango y lo que traen los que ha pasado: no se puede cobrar dos veces. */
	private static void subir(ServerPlayer j, int n) {
		UUID id = j.getUUID();
		int antes = Parcelas.cuenta(id).rango;
		List<Escalon> nuevos = ESCALONES.subList(antes, n);
		int tiradas = nuevos.stream().mapToInt(Escalon::tiradas).sum();
		boolean aura = nuevos.stream().anyMatch(e -> e.aura != null);
		Parcelas.cambiar(id, c -> {
			// Solo a quien nunca ha tenido otro: quien ha elegido uno, o ninguno, lo conserva.
			if (c.rango == 0 && c.titulo == null && c.titulos.isEmpty()) {
				c.titulo = CLAVE;
			}
			c.rango = n;
			c.fichas += tiradas;
			if (aura) {
				c.auras.add(AURA.clave());
			}
		});
		if (Notificaciones.quiere(j, Notificaciones.Tipo.LUGARES)) {
			contar(j, tiradas, aura);
		}
		// Quien ya jugaba antes de que hubiera rangos recibe el suyo sin que se anuncie.
		if (n >= SONADO && antes > 0) {
			Notificaciones.aTodos(Notificaciones.Tipo.JUGADORES, Texto.destacado("evento", "&f&l" + Parcelas.nombre(id) + " &fha alcanzado el rango &6«" + nombre(id) + "»&f."), q -> q != j && !Juegos.juega(q));
		}
	}

	/** Con el modpack, una tarjeta dorada. Sin él, un logro de Minecraft y una línea en el chat. */
	private static void contar(ServerPlayer j, int tiradas, boolean aura) {
		UUID id = j.getUUID();
		String nombre = nombre(id), regalo = tiradas == 0 ? "" : "Tienes " + tiradas(tiradas) + " en la Calvomática. ", estrellas = aura ? "Has conseguido el aura «Estrellas». " : "";
		boolean puesto = es(Parcelas.cuenta(id).titulo);
		String detalle = (regalo + estrellas + (puesto ? "Tu título ya se ve sobre tu cabeza." : "Su título está en tu colección.")).strip();
		if (!Peticiones.avisar(j, new AvisoPayload(CLAVE, "titulos", TITULO, nombre, "Rango " + Parcelas.cuenta(id).rango, detalle, A_LA_VISTA))) {
			LogroDeSerie.mostrar(j, new ItemStack(Items.NAME_TAG), nombre);
			j.sendSystemMessage(Texto.aviso("&aTu rango de vecino es &6«" + nombre + "»&a. &f" + detalle + " ").append(
				Bedrock.es(j) ? Texto.de("&7Escribe &e/rango &7para ver el siguiente.") : Texto.boton("&a[Ver los rangos]", "/rango", "&7Qué da cada uno y cómo subir")));
		}
	}

	// --- La ventana -----------------------------------------------------------------------------------------

	/** De dónde salen los puntos. @param van los que lleva; @param de los que hay, o 0 si no se acaban */
	private record Fuente(String icono, String nombre, String cada, int van, int de, String lleva, String orden) {
		boolean completa() {
			return this.de > 0 && this.van >= this.de;
		}

		ActionButton boton() {
			return Ventanas.boton(this.icono, (this.completa() ? "&a✔ " : "&f") + this.nombre, "&7" + this.cada + " · " + (this.lleva != null ? this.lleva : this.van + " de " + this.de), ANCHO, Ventanas.orden(this.orden));
		}
	}

	/** Los que hay entre todas las historias. */
	private static int capitulos() {
		return Misiones.vecinos().stream().mapToInt(v -> Misiones.historia(v).capitulos.size()).sum() + Serie.total();
	}

	private static List<Fuente> fuentes(ServerPlayer j) {
		UUID id = j.getUUID();
		int semanas = Parcelas.cuenta(id).semanas;
		int[] ciudad = Descubre.cuantos(j), mundo = Explora.cuantos(j);
		Monumento obra = Monumento.actual();
		int pone = Math.min(Recompensas.MINIMO, Parcelas.aportado(id, obra));
		return List.of(
			new Fuente("filled_map", "Misiones de los vecinos", CAPITULO + " puntos por capítulo", capitulos(id), capitulos(), null, "/misiones"),
			new Fuente("target", "Semanas completas", SEMANA + " puntos por semana", semanas, 0, semanas == 0 ? "ninguna todavía" : semanas == 1 ? "llevas una" : "llevas " + semanas, "/perfil semana"),
			new Fuente("spyglass", "Lugares del mundo", MUNDO + " puntos por lugar", mundo[0], mundo[1], null, "/descubrir mundo"),
			new Fuente("compass", "Lugares de la ciudad", "Un punto por lugar", ciudad[0], ciudad[1], null, "/descubrir ciudad"),
			new Fuente("nether_star", "Aportar " + obra.a(), "Un punto por cada ¤" + MONEDAS, pone, Recompensas.MINIMO, obra.terminada() ? "obra terminada" : "¤" + pone + " de ¤" + Recompensas.MINIMO, "/monedas estatua"),
			new Fuente("bundle", "Recados", "Un punto por recado", recados(id), RECADOS, null, "/misiones recados"),
			new Fuente("crossbow", "Trofeos y corona", TROFEO + " puntos cada uno", trofeos(id), Especie.values().length + 1, null, "/perfil trofeos")
		);
	}

	/** Lo que más le conviene hacer ahora (icono, nombre, detalle y orden), o null si no queda nada para hoy. */
	private static String[] conviene(ServerPlayer j) {
		UUID id = j.getUUID();
		int hechas = Semana.hechas(id), faltan = Semana.BASTAN - hechas;
		int[] ciudad = Descubre.cuantos(j), mundo = Explora.cuantos(j);
		boolean semana = !Semana.completa(id), mision = Misiones.quedanHoy(id) > 0 && (Misiones.historias(id) < Misiones.vecinos().size() || Serie.toca(id) != null);
		String van = " · " + capitulos(id) + " de " + capitulos();
		return semana && faltan <= 2 ? new String[] {"target", "Completa la semana", (faltan <= 1 ? "Te falta una misión semanal" : "Te faltan " + faltan + " misiones semanales") + ": " + SEMANA + " puntos", "/perfil semana"}
			: Misiones.conRecado(id) ? new String[] {"bundle", "Termina tu recado", "Un punto por recado", "/misiones"}
			: Misiones.activa(id) != null ? new String[] {"filled_map", "Sigue tu misión", CAPITULO + " puntos por capítulo" + van, "/misiones"}
			: mision ? new String[] {"filled_map", "Haz una misión", CAPITULO + " puntos por capítulo" + van, "/misiones"}
			: ciudad[0] < ciudad[1] ? new String[] {"compass", "Descubre la ciudad", "Te faltan " + (ciudad[1] - ciudad[0]) + " lugares", "/descubrir ciudad"}
			: semana ? new String[] {"target", "Haz las misiones semanales", SEMANA + " puntos al completar la semana", "/perfil semana"}
			: !Recados.pendientes(id).isEmpty() && recados(id) < RECADOS ? new String[] {"bundle", "Haz un recado", "Un punto por recado", "/misiones recados"}
			: mundo[0] < mundo[1] ? new String[] {"spyglass", "Explora el mundo", MUNDO + " puntos por cada lugar nuevo", "/descubrir mundo"}
			: null;
	}

	static void abrir(ServerPlayer j) {
		UUID id = j.getUUID();
		int puntos = puntos(id), tiene = Parcelas.cuenta(id).rango;
		Escalon sigue = siguiente(id);
		int[] tramo = tramo(id);
		List<List<MutableComponent>> filas = IntStream.rangeClosed(1, ESCALONES.size()).mapToObj(n -> {
			Escalon e = ESCALONES.get(n - 1);
			String color = n == tiene ? "&6" : n < tiene ? "&a" : "&f";
			return List.of(Texto.de(color + e.nombre() + (n <= tiene ? " ✔" : "")), Texto.de("&e" + e.puntos + " puntos"), Texto.de("&7" + (e.extra() == null ? "Su título" : "Su título y " + e.extra())));
		}).toList();
		int faltan = sigue == null ? 0 : Math.max(0, sigue.puntos - puntos);
		List<DialogBody> cuerpo = List.of(
			Ventanas.cifras(new Ventanas.Cifra("Tu rango", tiene == 0 ? "Ninguno todavía" : nombre(id)), new Ventanas.Cifra("Tus puntos", String.valueOf(puntos))),
			Ventanas.barra(tramo[0], tramo[1], sigue == null ? "&aHas llegado al último rango."
				: faltan == 0 ? "&fEnseguida recibirás el rango &6«" + ESCALONES.get(con(puntos) - 1).nombre() + "»&f."
				: "&f" + (faltan == 1 ? "Te falta un punto" : "Te faltan &e" + faltan + " puntos&f") + " para &6«" + sigue.nombre() + "»&f."),
			Ventanas.tabla("Rango:200,Desde:110,Qué da", filas)
		);
		List<ActionButton> botones = new ArrayList<>();
		String[] ahora = sigue == null ? null : conviene(j);
		if (ahora != null) {
			botones.add(Ventanas.principal(Ventanas.boton(ahora[0], "&e&l" + ahora[1], "&7" + ahora[2], ANCHO, Ventanas.orden(ahora[3]))));
		}
		// La recomendada ya está arriba, en dorado: no se repite.
		fuentes(j).stream().filter(f -> ahora == null || !f.orden.equals(ahora[3])).forEach(f -> botones.add(f.boton()));
		botones.add(Ventanas.discreto(Ventanas.boton("name_tag", "Mis títulos", "&7Elige el que se ve sobre tu cabeza", ANCHO, Ventanas.orden("/perfil titulos"))));
		Ventanas.abrir(j, "&l" + TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), botones, Ventanas.boton("Cerrar", null, 100, null), 2);
	}
}
