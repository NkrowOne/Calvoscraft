package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.orden;

import eu.pb4.graves.grave.Grave;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Plano;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * «Mi perfil»: todo lo del jugador en un sitio, repartido en pestañas. Con el modpack van todas en la misma ventana y se cambia de una a otra al momento
 * (las dibuja cliente/PerfilPropio.java); sin él y en Bedrock, cada pestaña es una ventana y las demás salen como botones al final.
 * Para añadir algo basta una {@link Opcion} en su pestaña.
 */
public final class Perfil {
	/** Lo que caben en «Para hoy» y en la lista de amigos. */
	private static final int FILAS = 4;
	private static final int ANCHO = 122;

	private enum Pestana {
		HOY("Hoy", "bell"), PROGRESO("Progreso", "target"), CASA("Mi casa", "grass_block"), CIUDAD("Ciudad", "compass"), AMIGOS("Amigos", "player_head"), AJUSTES("Ajustes", "comparator"), AVISOS("Avisos", "bell"),
		/** Se abre desde Ajustes. */
		NOTIFICACIONES("Notificaciones", "bell"),
		/** Se abre desde Ciudad: lo que no es una actividad. */
		TIENDAS("Tiendas y lugares", "emerald"),
		/** También desde Ciudad: lo que se hace al otro lado de la muralla. */
		FUERA("Fuera de la ciudad", "spyglass");

		final String nombre, icono;

		Pestana(String nombre, String icono) {
			this.nombre = nombre;
			this.icono = icono;
		}

		String clave() {
			return this.name().toLowerCase();
		}

		/** Si es una de las páginas que se abren desde Ciudad. */
		boolean deCiudad() {
			return this == TIENDAS || this == FUERA;
		}

		/** Si sale entre las pestañas. */
		boolean aLaVista() {
			return this != NOTIFICACIONES && !this.deCiudad();
		}
	}

	/** Cómo se dibuja: una fila entera, un cuadrado con su figura, una ficha con más datos, un botón dentro de la ficha anterior, una línea al pie, un interruptor, el botón de arriba,
	 * una foto grande, una foto pequeña, una línea corta o lo que lleva a otra página. */
	private enum Forma {
		FILA, AZULEJO, FICHA, DENTRO, PIE, INTERRUPTOR, ARRIBA, PORTADA, ESTAMPA, LINEA, PUERTA
	}

	/** Una cosa que se puede abrir. Se crea con {@link #opcion} y se completa con lo que haga falta. */
	private static final class Opcion {
		final Forma forma;
		final String figura, icono, nombre, detalle;
		final Action accion;
		String seccion, cara, pulsa, grande, abre, foto;
		int van = -1, de;
		boolean destaca, lejos, enCurso;
		/** Los segundos que le quedan, los mismos que dice su detalle: con el modpack bajan a la vista. */
		int queda;
		Boolean puesto;

		private Opcion(Forma forma, String figura, String icono, String nombre, String detalle, Action accion) {
			this.forma = forma;
			this.figura = figura;
			this.icono = icono;
			this.nombre = nombre;
			this.detalle = detalle;
			this.accion = accion;
		}

		Opcion en(String seccion) {
			this.seccion = seccion;
			return this;
		}

		Opcion lleva(int van, int de) {
			this.van = van;
			this.de = de;
			return this;
		}

		/** Lo que se lee en su botón. */
		Opcion pulsa(String texto) {
			this.pulsa = texto;
			return this;
		}

		/** La de su tarjeta (herramientas/generar_fondos.py), si no se llama como su figura. */
		Opcion foto(String cual) {
			this.foto = cual;
			return this;
		}

		/** Está pasando ahora: va lo primero. @param avisa si aún espera algo de él; @param queda los segundos que dice su detalle, o 0 */
		Opcion ahora(boolean avisa, int queda) {
			this.enCurso = true;
			this.destaca = avisa;
			this.queda = queda;
			return this;
		}

		/** Lleva una exclamación: aquí, o en algo que se abre desde aquí, hay algo que espera al jugador. Lo que ahora no puede abrir no avisa. */
		Opcion avisa(boolean si) {
			this.destaca = si && !this.lejos;
			return this;
		}

		/** Solo funciona dentro de la ciudad: fuera sale apagado y lo dice. */
		Opcion enCiudad(ServerPlayer j) {
			this.lejos = !Viajes.estaEnCasa(j);
			return this;
		}

		String ayuda() {
			return this.lejos ? "Solo en la ciudad" : this.detalle;
		}

		ActionButton boton(Pestana p, boolean propia) {
			ActionButton b = Ventanas.boton(this.nombre, this.ayuda().isEmpty() ? null : "&7" + this.ayuda() + (!propia && this.van >= 0 ? " · " + this.van + " de " + this.de : ""), ANCHO, this.accion);
			if (this.cara != null) {
				b = Ventanas.con(b, "cara=" + this.cara);
			}
			if (!propia) {
				b = Ventanas.avisa(b, this.destaca);
				return this.cara != null ? b : Ventanas.con(b, "icono=" + this.icono + ";dibujo=" + this.figura + ";figura=" + this.figura);
			}
			StringBuilder m = new StringBuilder("zona=" + this.forma.name().toLowerCase() + ";de=" + p.clave() + ";figura=" + this.figura);
			if (this.seccion != null) {
				m.append(";sec=").append(this.seccion);
			}
			if (this.van >= 0) {
				m.append(";cuenta=").append(this.van).append("/").append(this.de);
			}
			if (this.pulsa != null) {
				m.append(";pulsa=").append(this.pulsa);
			}
			if (this.grande != null) {
				m.append(";grande=").append(this.grande);
			}
			if (this.abre != null) {
				m.append(";abre=").append(this.abre);
			}
			if (this.foto != null) {
				m.append(";fondo=").append(this.foto);
			}
			if (this.puesto != null) {
				m.append(";puesto=").append(this.puesto ? 1 : 0);
			}
			if (this.queda > 0) {
				m.append(";queda=").append(this.queda);
			}
			return Ventanas.con(b, m + (this.destaca ? ";destaca" : "") + (this.lejos ? ";lejos" : ""));
		}

		/** Para quien no ve el dibujo: lo mismo, en una línea. */
		String enTexto() {
			return "&e" + this.nombre + "&f: " + this.ayuda() + (this.van >= 0 ? " &7· &f" + this.van + " de " + this.de : "");
		}
	}

	private static final Map<UUID, Pestana> ULTIMA = new HashMap<>();

	private Perfil() {
	}

	private static Opcion opcion(Forma f, String figura, String icono, String nombre, String detalle, String orden) {
		return new Opcion(f, figura, icono, nombre, detalle, orden(orden));
	}

	// ---- Abrirlo ----

	static void abrir(ServerPlayer j) {
		abrir(j, Pestana.HOY);
	}

	/** Como estaba: en la pestaña de la que se salió. */
	static void volver(ServerPlayer j) {
		mostrar(j, null);
	}

	static void abrir(ServerPlayer j, String cual) {
		for (Pestana p : Pestana.values()) {
			if (p.clave().equals(cual)) {
				abrir(j, p);
			}
		}
	}

	private static void abrir(ServerPlayer j, Pestana p) {
		mostrar(j, p);
	}

	static List<String> pestanas() {
		return java.util.Arrays.stream(Pestana.values()).map(Pestana::clave).toList();
	}

	public static void olvidar(UUID id) {
		ULTIMA.remove(id);
	}

	/** Las dibuja quien lleva el modpack que trae este menú, el mismo que estrena los amigos en el mapa. Uno más viejo recibe las ventanas sueltas. */
	private static boolean dibuja(ServerPlayer j) {
		return Amigos.conMapa(j);
	}

	/** @param pedida null para la última que se vio */
	private static void mostrar(ServerPlayer j, Pestana pedida) {
		UUID id = j.getUUID();
		Recordatorio.visto(j);
		int nuevos = Buzon.nuevos(id);
		if (dibuja(j)) {
			Camino.orden(j, COMO_ESTABA, () -> propia(j, pedida, nuevos));
			return;
		}
		Pestana p = pedida != null ? pedida : ULTIMA.getOrDefault(id, Pestana.HOY);
		ULTIMA.put(id, p);
		if (Formularios.usa(j)) {
			Camino.orden(j, COMO_ESTABA, () -> enTarjetas(j, p, nuevos));
		} else {
			Camino.orden(j, "perfil " + p.clave(), () -> suelta(j, p, nuevos));
		}
	}

	/** Cómo se vuelve a él cuando todas sus pestañas están en la misma ventana. */
	private static final String COMO_ESTABA = "perfil volver";

	private static void propia(ServerPlayer j, Pestana pedida, int nuevos) {
		List<ActionButton> botones = new ArrayList<>();
		for (Pestana p : Pestana.values()) {
			List<Opcion> l = opciones(j, p);
			long avisos = l.stream().filter(o -> o.destaca).count();
			if (p != Pestana.AVISOS && p.aLaVista()) {
				botones.add(Ventanas.con(Ventanas.boton(p.nombre, null, ANCHO, orden("/perfil " + p.clave())), "zona=pestana;clave=" + p.clave() + (avisos > 0 ? ";cuantos=" + avisos : "")));
			}
			l.forEach(o -> botones.add(o.boton(p, true)));
		}
		botones.add(Ventanas.con(Ventanas.boton(Texto.numero(Parcelas.cuenta(j.getUUID()).monedas), "&7Mis monedas", ANCHO, orden("/monedas")), "zona=monedas"));
		botones.add(Ventanas.con(Ventanas.boton("Avisos", null, ANCHO, orden("/perfil avisos")), "zona=campana" + (nuevos > 0 ? ";cuantos=" + nuevos : "")));
		botones.add(Ventanas.con(Ventanas.boton("Gestionar", null, ANCHO, orden("/perfil notificaciones")), "zona=gestionar;abre=" + Pestana.NOTIFICACIONES.clave()));
		String rango = Rango.nombre(j.getUUID());
		int[] tramo = Rango.tramo(j.getUUID());
		botones.add(Ventanas.con(Ventanas.boton(rango == null ? "Tu primer rango" : rango, "&7Rango de vecino", ANCHO, orden("/rango")), "zona=rango"));
		String marcas = "v=1;perfil=" + j.getGameProfile().name() + ";hecho=" + tramo[0] * 100 / tramo[1] + (pedida != null ? ";abre=" + pedida.clave() : "");
		Ventanas.abrir(j, Marca.poner(Texto.de("&lMi perfil"), marcas), true, DialogAction.CLOSE, List.of(), List.of(), botones, Ventanas.boton("Cerrar", null, 100, null), 3);
	}

	/** En Bedrock: las mismas pestañas y, en cada una, el mismo reparto que en Java. */
	private static void enTarjetas(ServerPlayer j, Pestana p, int nuevos) {
		List<Opcion> l = opciones(j, p);
		if (p == Pestana.AVISOS) {
			Buzon.vistos(j.getUUID());
		}
		List<Opcion> azulejos = l.stream().filter(o -> o.forma == Forma.AZULEJO).toList();
		Camino.Paso paso = Camino.ventana(j, "Mi perfil", Perfil::volver);
		String rango = Rango.nombre(j.getUUID());
		int[] tramo = Rango.tramo(j.getUUID());
		Aspecto a = Aspecto.perfil(j, switch (p) {
			case HOY, AVISOS -> "perfil";
			case PROGRESO -> "progresos";
			case CASA -> "parcela";
			case CIUDAD, TIENDAS -> "juegos";
			case FUERA -> "salvaje";
			case AMIGOS -> "amigos";
			case AJUSTES, NOTIFICACIONES -> "ajustes";
		}, switch (p) {
			case HOY, AMIGOS -> azulejos.size() > 6 ? 'e' : 'd';
			case PROGRESO -> 'p';
			case CASA -> 'h';
			case CIUDAD -> 'c';
			case FUERA -> 'f';
			default -> 'l';
		}, rango == null ? "Tu primer rango" : rango, tramo[0], tramo[1]);
		for (Pestana q : Pestana.values()) {
			if (q.aLaVista() && q != Pestana.AVISOS) {
				boolean esta = q == p || q == Pestana.AJUSTES && p == Pestana.NOTIFICACIONES || q == Pestana.CIUDAD && p.deCiudad();
				a.pestana(q.nombre, esta, esta ? 0 : (int) opciones(j, q).stream().filter(o -> o.destaca).count(), () -> abrir(j, q));
			}
		}
		a.pestana("", p == Pestana.AVISOS, p == Pestana.AVISOS ? 0 : nuevos, () -> abrir(j, Pestana.AVISOS));
		if (p.deCiudad()) {
			a.rotulo("Actividades", () -> abrir(j, Pestana.CIUDAD));
		} else if (p == Pestana.NOTIFICACIONES) {
			a.rotulo(Notificaciones.silencio(j) ? "Reactivar" : "Silenciar una hora", () -> AvisosBedrock.ordenar(j, "/perfil silencio"));
		} else {
			a.hueco(1);
		}
		switch (p) {
			case HOY, AMIGOS -> {
				List<Opcion> filas = l.stream().filter(o -> o.forma == Forma.FILA).toList();
				a.rotulo(filas.isEmpty() ? "Para hoy" : filas.getFirst().seccion).rotulo(azulejos.getFirst().seccion);
				filas.forEach(o -> a.cosa(cosa(j, p, o)));
				a.hueco(FILAS - filas.size());
				azulejos.forEach(o -> a.cosa(cosa(j, p, o)));
			}
			case PROGRESO -> l.forEach(o -> a.cosa(cosa(j, p, o)));
			case CASA -> {
				a.rotulo("Mis parcelas");
				int puestos = 0;
				for (Opcion o : l.stream().filter(o -> o.forma != Forma.AZULEJO).toList()) {
					// Cada una, con sus dos botones.
					if (o.forma == Forma.FICHA && puestos % 2 == 1) {
						a.hueco(1);
						puestos++;
					}
					a.cosa(cosa(j, p, o));
					puestos++;
				}
				a.hueco(2 * Plano.Tamano.values().length - puestos).rotulo("Mis casas").rotulo("Mis objetos");
				azulejos.forEach(o -> a.cosa(cosa(j, p, o)));
			}
			case CIUDAD, FUERA -> {
				a.rotulo(l.getFirst().seccion);
				l.forEach(o -> a.cosa(cosa(j, p, o)));
			}
			case NOTIFICACIONES -> {
				List<Aspecto.Cosa> tipos = new ArrayList<>(), discord = new ArrayList<>();
				for (Notificaciones.Tipo t : Notificaciones.Tipo.values()) {
					boolean si = Notificaciones.activado(j, t);
					tipos.add(new Aspecto.Cosa(Aspecto.figura(t.figura), t.nombre, si ? t.trae : t.calla, () -> AvisosBedrock.ordenar(j, "/perfil aviso " + t.clave())).encendida(si).apagada(!si || Notificaciones.silencio(j)));
					Boolean ivy = t.discord == null ? null : Vinculos.elegido(j, t.discord);
					if (ivy != null) {
						discord.add(new Aspecto.Cosa(Aspecto.figura("discord"), t.nombre, ivy ? "Ivy te avisa" : "Ivy no te avisa", () -> AvisosBedrock.ordenar(j, "/perfil aviso " + t.clave() + " discord")).encendida(ivy).apagada(!ivy));
					}
				}
				enFilas(a, Notificaciones.silencio(j) ? "Silenciadas hasta las " + Notificaciones.hasta(j) + ". Lo importante llega al chat" : "Elige qué avisos aparecen en tu pantalla", tipos);
				enFilas(a, "También en Discord", discord);
			}
			default -> {
				Map<String, List<Aspecto.Cosa>> secciones = new LinkedHashMap<>();
				l.forEach(o -> secciones.computeIfAbsent(Objects.requireNonNullElse(o.seccion, p == Pestana.AVISOS ? "Avisos" : "Administración"), s -> new ArrayList<>()).add(cosa(j, p, o)));
				if (secciones.isEmpty()) {
					a.rotulo("No tienes avisos. Aquí aparecerán las novedades ocurridas en tu ausencia");
				}
				secciones.forEach((nombre, suyas) -> enFilas(a, nombre, suyas));
			}
		}
		if (paso.vuelve()) {
			a.volver(() -> Camino.volver(j, paso));
		}
		Formularios.de(paso, () -> a.mandar(() -> true, () -> {
		}));
	}

	/** Un grupo de una página de fichas: de tres en tres, con su nombre delante de la primera fila. */
	private static void enFilas(Aspecto a, String nombre, List<Aspecto.Cosa> l) {
		for (int i = 0; i < l.size(); i += 3) {
			if (i == 0) {
				a.rotulo(nombre);
			} else {
				a.hueco(1);
			}
			List<Aspecto.Cosa> fila = l.subList(i, Math.min(i + 3, l.size()));
			fila.forEach(a::cosa);
			a.hueco(3 - fila.size());
		}
	}

	private static Aspecto.Cosa cosa(ServerPlayer j, Pestana p, Opcion o) {
		Aspecto.Cosa c = new Aspecto.Cosa(o.cara != null ? "ui/icon_steve" : Aspecto.figura(o.figura), o.nombre, o.ayuda(), () -> Formularios.hacer(j, o.boton(p, false), Map.of())).avisa(o.destaca).apagada(o.lejos);
		if (o.forma == Forma.PORTADA || o.forma == Forma.ESTAMPA || o.forma == Forma.PUERTA || o.forma == Forma.FILA && p != Pestana.AVISOS) {
			c.foto(o.foto != null ? o.foto : o.figura, o.forma == Forma.PORTADA || o.forma == Forma.ESTAMPA);
		}
		return o.van >= 0 ? c.lleva(o.van, o.de) : o.grande != null ? c.puesto(o.grande) : o.forma == Forma.FICHA && o.puesto != null ? c.encendida(o.puesto) : o.pulsa != null ? c.pulsa(o.pulsa) : c;
	}

	private static void suelta(ServerPlayer j, Pestana p, int nuevos) {
		if (p == Pestana.NOTIFICACIONES) {
			notificacionesSueltas(j);
			return;
		}
		List<Opcion> l = opciones(j, p);
		List<DialogBody> cuerpo = new ArrayList<>();
		if (p == Pestana.HOY) {
			cuerpo.add(Ventanas.cifras(new Ventanas.Cifra("Rango", Objects.requireNonNullElse(Rango.nombre(j.getUUID()), "Sin rango")), new Ventanas.Cifra("Monedas", Texto.numero(Parcelas.cuenta(j.getUUID()).monedas)), new Ventanas.Cifra("Avisos", nuevos == 0 ? "Ninguno" : nuevos == 1 ? "1 nuevo" : nuevos + " nuevos")));
		}
		String lineas = String.join("\n", l.stream().filter(o -> o.forma == Forma.FILA || o.van >= 0).map(Opcion::enTexto).toList());
		if (p == Pestana.PROGRESO) { // Son muchas: de tres en tres, y el detalle, al pasar por su botón.
			StringBuilder t = new StringBuilder();
			List<Opcion> van = l.stream().filter(o -> o.van >= 0).toList();
			for (int i = 0; i < van.size(); i++) {
				t.append(i == 0 ? "" : i % 3 == 0 ? "\n" : " &7· ").append("&e").append(van.get(i).nombre).append(" &f").append(van.get(i).van).append(" de ").append(van.get(i).de);
			}
			cuerpo.add(Ventanas.texto(t.toString()));
		} else if (!lineas.isEmpty()) {
			cuerpo.add(Ventanas.texto(lineas));
		} else if (p == Pestana.AVISOS && l.isEmpty()) {
			cuerpo.add(Ventanas.texto("&fNo tienes avisos. Aquí aparecerán las novedades ocurridas en tu ausencia."));
		}
		if (p == Pestana.AVISOS) {
			Buzon.vistos(j.getUUID());
		}
		List<ActionButton> botones = new ArrayList<>(l.stream().map(o -> o.boton(p, false)).toList());
		for (Pestana q : Pestana.values()) {
			if (q != p && q.aLaVista() && !(p.deCiudad() && q == Pestana.CIUDAD)) {
				boolean avisa = q == Pestana.AVISOS ? nuevos > 0 : opciones(j, q).stream().anyMatch(o -> o.destaca);
				botones.add(Ventanas.avisa(Ventanas.discreto(Ventanas.boton(q.icono, q.nombre + (q == Pestana.AVISOS && nuevos > 0 ? " &e" + nuevos : ""), null, ANCHO, orden("/perfil " + q.clave()))), avisa));
			}
		}
		Ventanas.abrir(j, "&lMi perfil" + (p == Pestana.HOY ? "" : " · " + p.nombre), true, DialogAction.CLOSE, cuerpo, List.of(), botones, Ventanas.boton("Cerrar", null, 100, null), 3);
	}

	private static void notificacionesSueltas(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		for (Notificaciones.Tipo t : Notificaciones.Tipo.values()) {
			boolean si = Notificaciones.activado(j, t);
			botones.add(Ventanas.boton(si ? "lime_dye" : "gray_dye", (si ? "&a" : "&7") + t.nombre + ": " + (si ? "sí" : "no"), "&7" + (si ? t.trae : t.calla), 180, orden("/perfil aviso " + t.clave())));
		}
		boolean calla = Notificaciones.silencio(j);
		botones.add(Ventanas.discreto(Ventanas.boton("clock", calla ? "Reactivar las notificaciones" : "Silenciar una hora", null, 180, orden("/perfil silencio"))));
		String t = calla ? "&eSilenciadas hasta las " + Notificaciones.hasta(j) + ". &fLas peticiones, los eventos y los ataques a tu base llegan al chat."
			: "&fElige qué avisos aparecen en tu pantalla. Si silencias las peticiones, los eventos o los ataques a tu base, llegarán al chat.";
		Ventanas.abrir(j, "&lMi perfil · Notificaciones", true, DialogAction.CLOSE, List.of(Ventanas.texto(t)), List.of(), botones, Ventanas.boton("Cerrar", null, 100, null), 2);
	}

	// ---- Qué hay en cada pestaña ----

	private static List<Opcion> opciones(ServerPlayer j, Pestana p) {
		return switch (p) {
			case HOY -> hoy(j);
			case PROGRESO -> progreso(j);
			case CASA -> casa(j);
			case CIUDAD -> ciudad(j);
			case TIENDAS -> tiendas(j);
			case FUERA -> fuera(j);
			case AMIGOS -> amigos(j);
			case AJUSTES -> ajustes(j);
			case AVISOS -> avisos(j);
			case NOTIFICACIONES -> notificaciones(j);
		};
	}

	/** Uno de los que anuncia {@link Consejos}, con la ventana en la que se cuenta. */
	private static final String TORNEO = "clasificacion", ASALTO = "juego_creeper";

	private record Evento(LocalDateTime cuando, String figura, String icono, String nombre, String foto, String orden) {
	}

	/** La votación, la convocatoria o la partida que hay ahora mismo, con lo que puede hacer en ella; null si no hay ninguna. */
	private static Opcion juego(ServerPlayer j) {
		boolean cerca = Viajes.estaEnCasa(j);
		if (Juegos.votacion() instanceof Votacion v) {
			Integer mio = v.voto(j);
			int s = Juegos.faltan();
			return opcion(Forma.FILA, "juegos", "tnt", mio == null ? "Votación en curso" : "Has votado " + v.opciones.get(mio).nombre, (mio == null ? "Elige el próximo juego · Quedan " : "Participas · Sorteo en ") + s + " s", "/juegos").pulsa(mio == null ? "Votar" : "Ver").ahora(mio == null, s);
		}
		Partida p = Juegos.actual();
		if (p == null || !Juegos.enEspera() && !Juegos.enJuego()) {
			return null;
		}
		String nombre = Juegos.enAsalto() ? "Asalto del Rey Creeper" : Juegos.enTorneo() ? "Torneo: " + p.tipo.nombre : p.tipo.nombre, foto = Juegos.enAsalto() ? "asalto" : Juegos.enTorneo() ? "torneo" : "juegos", figura = "juego_" + p.tipo.clave();
		if (Juegos.enEspera()) {
			int s = Juegos.faltan();
			boolean puede = Juegos.espera(j);
			return opcion(Forma.FILA, figura, "tnt", nombre, (Juegos.apuntado(j) ? "Participas · " : "") + "Empieza en " + s + " s", puede ? "/juegos participar" : "/juegos").pulsa(puede ? cerca ? "Participar" : "Ir a jugar" : "Ver").foto(foto).ahora(puede, s);
		}
		if (Juegos.juega(j)) {
			return opcion(Forma.FILA, figura, "tnt", nombre, "Estás en la partida", "/juegos").pulsa("Ver").foto(foto).ahora(false, 0);
		}
		long n = p.todos.stream().filter(t -> t.juega && Juegos.juega(t.j)).count(); // Sin los que se han marchado.
		return opcion(Forma.FILA, figura, "tnt", nombre, "En juego · " + (n == 1 ? "1 participante" : n + " participantes") + (cerca ? "" : " · Se ve desde la ciudad"), cerca ? "/juegos participar" : "/ciudad").pulsa(cerca ? "Ver la partida" : "Ir a la ciudad").foto(foto).ahora(!Juegos.porElRecord(), 0);
	}

	/** Los eventos de hoy, del más cercano al más lejano; primero, los que están en marcha. Destacan desde que se recuerdan en el chat ({@link Citas}). */
	private static List<Opcion> eventos() {
		List<Opcion> todos = new ArrayList<>();
		if (Caza.enMarcha()) {
			todos.add(opcion(Forma.FILA, "salvaje", "crossbow", "Noche de caza", "En marcha hasta las " + Caza.hasta(), "/caza").pulsa("Ver el camino").foto("caza").ahora(true, 0));
		}
		if (!Marcador.apagado() && !Torneo.toca().isAfter(LocalDateTime.now(Economia.ZONA))) {
			todos.add(opcion(Forma.FILA, TORNEO, "firework_rocket", "Torneo", Torneo.espera(), "/juegos eventos").pulsa("Ver").foto("torneo").ahora(true, 0));
		}
		List<Evento> l = new ArrayList<>();
		if (todos.stream().noneMatch(o -> o.figura.equals("salvaje"))) {
			l.add(new Evento(Caza.siguiente(), "salvaje", "crossbow", "Noche de caza", "caza", "/caza"));
		}
		if (!Marcador.apagado()) {
			l.add(new Evento(Torneo.toca(), TORNEO, "firework_rocket", "Torneo", "torneo", "/juegos eventos"));
			l.add(new Evento(Asalto.toca(), ASALTO, "creeper_head", "Asalto del Rey Creeper", "asalto", "/juegos eventos"));
		}
		if (Concurso.seVotara()) {
			l.add(new Evento(Concurso.abre(), "concurso", "nether_star", "Votación del concurso", "concurso", "/concurso"));
		}
		LocalDateTime ahora = LocalDateTime.now(Economia.ZONA);
		l.stream().filter(e -> e.cuando.isAfter(ahora) && e.cuando.toLocalDate().equals(ahora.toLocalDate())).sorted(Comparator.comparing(Evento::cuando))
			.map(e -> {
				long faltan = Math.ceilDiv(Duration.between(ahora, e.cuando).toSeconds(), 60);
				Opcion o = opcion(Forma.FILA, e.figura, e.icono, e.nombre, faltan > Citas.ANTES ? "Hoy a las " + Asalto.RELOJ.format(e.cuando) : "Empieza en " + faltan + " min, a las " + Asalto.RELOJ.format(e.cuando), e.orden).pulsa("Ver").foto(e.foto);
				return faltan > Citas.ANTES ? o : o.ahora(true, 0);
			}).forEach(todos::add);
		return todos;
	}

	private static boolean enCurso(List<Opcion> eventos, String figura) {
		return eventos.stream().anyMatch(o -> o.enCurso && o.figura.equals(figura));
	}

	/** Si hay un torneo, un asalto o una noche de caza en marcha o a punto de empezar. */
	static boolean hayEvento() {
		List<Opcion> l = eventos();
		return enCurso(l, TORNEO) || enCurso(l, ASALTO) || enCurso(l, "salvaje");
	}

	/** Si se está votando el concurso y falta su voto. */
	private static boolean vota(ServerPlayer j) {
		return Concurso.fase() == Concurso.Fase.VOTAR && Concurso.voto(j.getUUID()) == null && Concurso.puedeVotar(j);
	}

	/** Lo que está pasando ahora y lo que espera algo de él, primero lo que se puede recoger ya. Lo que ya ha hecho no ocupa sitio: entran el evento de hoy, los recados, su parcela y la obra de la ciudad. */
	private static List<Opcion> hoy(ServerPlayer j) {
		UUID id = j.getUUID();
		List<Opcion> l = new ArrayList<>();
		boolean regalo = Economia.pendiente(id), cobrado = Encargos.cobrado(id);
		Opcion juego = juego(j);
		if (juego != null) {
			l.add(juego);
		}
		List<Opcion> eventos = eventos();
		// El torneo o el asalto que ya se está jugando no se dice dos veces.
		eventos.stream().filter(o -> o.enCurso && !(juego != null && (Juegos.enTorneo() && o.figura.equals(TORNEO) || Juegos.enAsalto() && o.figura.equals(ASALTO)))).forEach(l::add);
		if (Carga.queda()) {
			l.add(opcion(Forma.FILA, "globo", "chest", "Globo de carga", "Ha aterrizado al " + Carga.rumbo() + " de la ciudad", "/globo").pulsa("Ver el camino").foto("globo").ahora(true, 0));
		}
		if (regalo) {
			int dia = Economia.diaDeRacha(id);
			Opcion o = opcion(Forma.FILA, "regalo", "chest", "Tu regalo de hoy", dia == 1 ? "Recógelo con Ivy en la plaza" : "Con este, " + dia + " días seguidos", "/perfil ivy").pulsa("Ir con Ivy");
			o.destaca = true;
			l.add(o);
		}
		Grave tumba = MuertesSeguidas.ultima(j);
		if (tumba != null) {
			l.add(opcion(Forma.FILA, "tumba", "recovery_compass", "Tu tumba", MenuTumba.donde(j, tumba) + " · " + MenuTumba.estado(j, tumba), "/tumba").pulsa("Ver").avisa(true));
		}
		if (vota(j)) {
			Opcion o = opcion(Forma.FILA, "concurso", "nether_star", "Concurso de construcción", "Vota tu obra favorita hasta las " + Concurso.hasta(), "/concurso").pulsa("Votar");
			o.destaca = true;
			l.add(o);
		}
		Encargos.Encargo e = Encargos.hoy();
		int lleva = cobrado ? 0 : Encargos.llevo(j);
		boolean listo = !cobrado && lleva >= e.cuanto();
		if (listo) {
			Opcion encargo = opcion(Forma.FILA, "ivy", "writable_book", "Encargo de Ivy", "Recoge ¤" + Encargos.PAGA + " en la plaza", "/perfil ivy").pulsa("Cobrar");
			encargo.destaca = true;
			l.add(encargo);
		}
		if (!Recorrido.completo(id)) {
			l.add(opcion(Forma.FILA, Recorrido.FIGURA, "book", "Tu pasaporte", Recorrido.resumen(j), "/pasaporte").lleva(Recorrido.van(id), Recorrido.TODOS).avisa(Recorrido.avisa(j)));
		}
		MenuPerfil.Renglon misiones = MenuPerfil.renglon(j, MenuPerfil.MISIONES), semana = MenuPerfil.renglon(j, MenuPerfil.SEMANALES);
		Misiones.Cometido activa = Misiones.enMarcha(id), semanal = Serie.toca(id);
		String fiesta = Fiestas.activa() ? Fiestas.paraHoy(j) : null;
		if (fiesta != null) {
			l.add(opcion(Forma.FILA, Fiestas.figura(), Fiestas.icono(), Fiestas.nombre(), fiesta, Fiestas.orden()).pulsa("Ver"));
		}
		if (activa != null && !activa.deFiesta() || activa == null && (misiones.van() < misiones.todos() || semanal != null) && Misiones.quedanHoy(id) > 0) {
			Opcion m = activa == null && semanal != null
				? opcion(Forma.FILA, "vecinos", "filled_map", Serie.NOMBRE, "Capítulo " + (semanal.n() + 1) + ", con " + Misiones.corto(semanal.quien()) + " · ¤" + semanal.paga(), "/misiones")
				: opcion(Forma.FILA, "vecinos", "filled_map", activa == null ? "Misiones de los vecinos" : (activa.recado() ? "Recado de " : "Misión de ") + Misiones.corto(activa.quien()), misiones.detalle(), "/misiones");
			m.destaca = misiones.aviso();
			l.add(m.destaca ? m.pulsa("Cobrar") : m.pulsa("Ver"));
		}
		if (Semana.hechas(id) < Semana.TAREAS) {
			l.add(opcion(Forma.FILA, "registro", "target", "Misiones semanales", semana.detalle(), "/perfil semana").lleva(semana.van(), semana.todos()));
		}
		if (!cobrado && !listo) {
			l.add(opcion(Forma.FILA, "ivy", "writable_book", "Encargo de Ivy", e.que(), "/perfil ivy").lleva(lleva, e.cuanto()));
		}
		eventos.stream().filter(o -> !o.enCurso).findFirst().ifPresent(l::add);
		List<String> recados = Recados.pendientes(id).stream().filter(r -> activa == null || !r.equals(activa.clave())).toList();
		if (!recados.isEmpty()) {
			l.add(opcion(Forma.FILA, "vecinos", "bundle", "Recados", String.join(" y ", recados.stream().map(r -> Misiones.corto(Recados.quien(r))).toList()) + " · ¤" + recados.stream().mapToInt(Recados::paga).sum(), "/misiones recados").pulsa("Ver"));
		}
		if (!Jornal.cobrado(id) && !Parcelas.de(id).isEmpty()) {
			l.add(opcion(Forma.FILA, "parcela", "bricks", "Construye en tu parcela", Jornal.MINUTOS + " minutos de obra · ¤" + Jornal.PAGA, "/parcela").lleva(Jornal.lleva(id), Jornal.MINUTOS));
		}
		Monumento obra = Monumento.actual();
		if (!obra.terminada()) {
			l.add(opcion(Forma.FILA, "estatuas", "nether_star", obra.titular(), "Fase " + (obra.fase() + 1) + " de " + Monumento.FASES + ": faltan ¤" + Texto.numero(obra.meta() - obra.lleva()), "/monedas estatua").pulsa("Ver"));
		}
		if (Contrarreloj.premio(id) > 0) { // La última: solo si queda sitio.
			l.add(opcion(Forma.FILA, Contrarreloj.FIGURA, "clock", Contrarreloj.NOMBRE, "Tu primera carrera de hoy · ¤" + Contrarreloj.premio(id), "/contrarreloj").pulsa("Ver"));
		}
		// Lo que está pasando ahora, lo primero; después, lo que avisa: la tumba, que se pierde, antes que nada, y el pasaporte, que puede esperar, al final.
		l.sort(Comparator.comparing(o -> o.enCurso ? 1 : !o.destaca ? 4 : o.figura.equals("tumba") ? 0 : o.figura.equals(Recorrido.FIGURA) ? 3 : 2));
		l = new ArrayList<>(l.subList(0, Math.min(FILAS, l.size())));
		l.forEach(o -> o.en("Para hoy"));
		for (Opcion o : List.of(
			opcion(Forma.AZULEJO, "baul", "purple_shulker_box", "Mi baúl", Baul.nuevo(j) ? "Tienes objetos nuevos" : "Guarda tus objetos a salvo", "/baul").enCiudad(j).avisa(Baul.nuevo(j)),
			opcion(Forma.AZULEJO, "parcela", "grass_block", "Mi parcela", "Viaja a tu parcela", "/parcela").enCiudad(j),
			opcion(Forma.AZULEJO, "cama", "red_bed", "Volver a casa", "Viaja al lugar que guardaste", "/casa"),
			opcion(Forma.AZULEJO, "poste", "bell", "Ir a la plaza", "El centro de la ciudad", "/ciudad"),
			opcion(Forma.AZULEJO, "salvaje", "spyglass", "Mundo salvaje", "Un lugar aleatorio. Hay combates entre jugadores", "/salvaje"),
			opcion(Forma.AZULEJO, "ivy", "writable_book", "Pregunta a Ivy", "Resuelve cualquier duda", "/ivy")
		)) {
			l.add(o.en("Accesos rápidos"));
		}
		if (Formularios.usa(j)) { // En Java, lo que lleva puesto se elige en el inventario, y los gestos tienen su tecla.
			l.add(opcion(Forma.AZULEJO, "coleccion", "armor_stand", "Mi aspecto", "Tu título, tu aura, tu gorro y tus efectos", "/perfil coleccion").en("Accesos rápidos"));
			if (hay("gestos")) {
				l.add(opcion(Forma.AZULEJO, "gestos", "armor_stand", "Gestos", "Saluda o baila", "/gestos").en("Accesos rápidos"));
			}
		}
		return l;
	}

	/**
	 * Algo que tiene pendiente, para el recordatorio de la entrada.
	 *
	 * @param haz lo que dice su nota, y dicho, cómo se nombra en una frase
	 */
	record Pendiente(String figura, String haz, String dicho) {
	}

	/** Lo mismo que avisa el menú, en el mismo orden. */
	static List<Pendiente> pendientes(ServerPlayer j) {
		UUID id = j.getUUID();
		List<Pendiente> l = new ArrayList<>();
		for (Opcion o : hoy(j)) {
			// Lo que está en curso, el pasaporte y lo que llega al baúl ya tienen su propio aviso.
			if (o.forma == Forma.FILA && o.destaca && !o.enCurso && !o.figura.equals(Recorrido.FIGURA)) {
				Pendiente p = switch (o.figura) {
					case "regalo" -> Monumento.fiesta(Economia.hoy()) ? new Pendiente("regalo", "Recoge tu regalo doble", "tu regalo doble de hoy") : new Pendiente("regalo", "Recoge tu regalo de hoy", "tu regalo de hoy");
					case "tumba" -> new Pendiente("tumba", "Recupera tus objetos", "los objetos de tu tumba");
					case "concurso" -> new Pendiente("concurso", "Vota en el concurso", "tu voto en el concurso");
					case "ivy" -> new Pendiente("ivy", "Cobra tu encargo", "el premio del encargo de Ivy");
					case "vecinos" -> new Pendiente("vecinos", "Cobra tu misión", "el premio de una misión");
					default -> new Pendiente(o.figura, o.nombre, o.nombre);
				};
				l.add(o.figura.equals("tumba") ? 0 : l.size(), p); // La tumba, lo primero: su protección se acaba.
			}
		}
		if (Serie.porAvisar(j)) {
			// Detrás de la tumba: el tablón enseña pocas notas y esta solo sale una vez por capítulo.
			String quien = Misiones.corto(Serie.toca(id).quien());
			l.add(!l.isEmpty() && l.getFirst().figura.equals("tumba") ? 1 : 0, Serie.hechos(id) == 0 ? new Pendiente("vecinos", "Empieza la historia semanal", "la historia semanal") : new Pendiente("vecinos", "Capítulo nuevo de " + quien, "el capítulo nuevo de " + quien));
		}
		int piden = Amistades.recibidas(id).size();
		if (piden > 0) {
			l.add(piden == 1 ? new Pendiente("amigos", "Contesta una solicitud", "una solicitud de amistad") : new Pendiente("amigos", "Contesta " + piden + " solicitudes", piden + " solicitudes de amistad"));
		}
		int paquetes = Paqueteria.porRecoger(id);
		if (paquetes > 0) {
			l.add(paquetes == 1 ? new Pendiente("paquetes", "Recoge un paquete", "un paquete") : new Pendiente("paquetes", "Recoge " + paquetes + " paquetes", paquetes + " paquetes"));
		}
		Pendiente plan = Recorrido.pendiente(j);
		if (plan != null) {
			l.add(plan);
		}
		// El de un paquete que sigue en el buzón ya está dicho.
		int avisos = (int) Buzon.de(id).stream().filter(r -> !r.visto && !(paquetes > 0 && Paqueteria.FIGURA.equals(r.figura))).count();
		if (avisos > 0) {
			l.add(avisos == 1 ? new Pendiente("campana", "Lee un aviso", "un aviso sin leer") : new Pendiente("campana", "Lee " + avisos + " avisos", avisos + " avisos sin leer"));
		}
		return l;
	}

	private static Opcion ficha(ServerPlayer j, int cual, String figura, String icono, String nombre, String detalle, String orden) {
		MenuPerfil.Renglon r = MenuPerfil.renglon(j, cual);
		return opcion(Forma.FICHA, figura, icono, nombre, detalle == null ? r.detalle() : detalle, orden).lleva(r.van(), r.todos()).avisa(r.aviso());
	}

	private static List<Opcion> progreso(ServerPlayer j) {
		int[] lugares = Descubre.cuantos(j), mundo = Explora.cuantos(j);
		UUID id = j.getUUID();
		List<Map.Entry<UUID, Integer>> puntos = Marcador.clasificacion();
		int puesto = 0;
		while (puesto < puntos.size() && !puntos.get(puesto).getKey().equals(id)) {
			puesto++;
		}
		boolean esta = puesto < puntos.size();
		Opcion clasificacion = opcion(Forma.FICHA, "clasificacion", "gold_ingot", "Clasificación", esta ? "Tienes " + puntos.get(puesto).getValue() + " puntos" : "Juega y consigue puntos", "/juegos clasificacion");
		clasificacion.grande = esta ? puesto + 1 + ".º" : null;
		String rango = Rango.nombre(id);
		int[] tramo = Rango.tramo(id);
		Opcion vecino = opcion(Forma.FICHA, "titulos", "name_tag", "Rango", rango == null ? "Consigue el primero" : rango, "/rango");
		return List.of(
			tramo[1] == 1 ? vecino : vecino.lleva(tramo[0], tramo[1]),
			ficha(j, MenuPerfil.MISIONES, "vecinos", "filled_map", "Misiones", "Historias de los vecinos", "/misiones"),
			ficha(j, MenuPerfil.SEMANALES, "registro", "target", "Semanales", null, "/perfil semana"),
			opcion(Forma.FICHA, "descubre", "compass", "Lugares", "Los de la ciudad", "/descubrir ciudad").lleva(lugares[0], lugares[1]),
			opcion(Forma.FICHA, "salvaje", "spyglass", "El mundo", "Lugares fuera de la ciudad", "/descubrir mundo").lleva(mundo[0], mundo[1]),
			opcion(Forma.FICHA, Recorrido.FIGURA, "book", "Mi pasaporte", Recorrido.completo(id) ? "Completado" : "Conoce la ciudad", "/pasaporte").lleva(Recorrido.van(id), Recorrido.TODOS).avisa(Recorrido.avisa(j)),
			ficha(j, MenuPerfil.PROGRESOS, "progresos", "feather", "Progresos", "Los de Minecraft", "/perfil progresos"),
			ficha(j, MenuPerfil.COLECCION, "coleccion", "armor_stand", "Mi colección", "Gorros, auras y títulos", "/perfil coleccion"),
			clasificacion
		);
	}

	private static List<Opcion> casa(ServerPlayer j) {
		List<Opcion> l = new ArrayList<>();
		for (Plano.Parcela p : Parcelas.de(j.getUUID())) {
			l.add(opcion(Forma.FICHA, Dibujo.parcela(p.tamano()), "grass_block", "Parcela " + p.id(), Administracion.mayuscula(p.tamano().nombre) + " · " + Inmobiliaria.Zona.de(p).nombre.replace("Barrio ", "").replace("de las", "Las"), "/parcela visitar " + p.id()).enCiudad(j).pulsa("Ir"));
			l.add(opcion(Forma.DENTRO, "parcela", "comparator", "Opciones de la " + p.id(), "Amigos, entrada, venta y más", "/parcela opciones " + p.id()).pulsa("Opciones"));
		}
		Plano.Tamano falta = Parcelas.siguiente(j.getUUID());
		if (falta != null) {
			l.add(opcion(Forma.FICHA, "venta", "oak_sign", l.isEmpty() ? "Tu primera parcela" : "Siguiente parcela", Administracion.mayuscula(falta.nombre) + " · " + (falta.precio == 0 ? "Gratis" : "¤" + Texto.numero(falta.precio)), "/parcela lista").pulsa(l.isEmpty() ? "Elegir" : "Ver"));
		}
		l.forEach(o -> o.en("Mis parcelas"));
		int casas = Casas.de(j.getUUID()).size();
		for (Opcion o : List.of(
			opcion(Forma.AZULEJO, "cama", "red_bed", "Volver a casa", casas > 1 ? "Elige entre tus " + casas + " casas" : "Al lugar guardado", casas > 1 ? "/casa lista" : "/casa"),
			opcion(Forma.AZULEJO, "bienvenida", "oak_door", "Establecer casa", "Ubicación actual", "/casa guardar"),
			opcion(Forma.AZULEJO, "base", "shield", "Mi base", Bases.tiene(j.getUUID()) ? "Centinela y torretas" : "Protege tu casa", "/base")
		)) {
			l.add(o.en("Mis casas"));
		}
		List<Opcion> objetos = new ArrayList<>(List.of(opcion(Forma.AZULEJO, "baul", "purple_shulker_box", "Mi baúl", Baul.nuevo(j) ? "Objetos nuevos" : Baul.usados(j) + " de " + Baul.huecos(j.getUUID()) + " huecos", "/baul").enCiudad(j).avisa(Baul.nuevo(j))));
		if (Formularios.usa(j) && Mochila.lleva(j)) {
			// En Java se abre con una tecla o con un clic en el inventario.
			objetos.add(opcion(Forma.AZULEJO, "mochila", "brown_bundle", "Mi mochila", "Abre la que llevas", "/mochila"));
		}
		if (hay("paquetes")) {
			int porRecoger = Paqueteria.porRecoger(j.getUUID());
			objetos.add(opcion(Forma.AZULEJO, "paquetes", "barrel", "Paquetes", porRecoger == 0 ? "Envía y recoge" : porRecoger + " por recoger", "/paquetes").enCiudad(j).avisa(porRecoger > 0));
		}
		if (hay("musica")) {
			objetos.add(opcion(Forma.AZULEJO, "musica", "music_disc_cat", "Música", "Graba tus discos", "/musica"));
		}
		objetos.forEach(o -> l.add(o.en("Mis objetos")));
		return l;
	}

	/** Un evento y cuándo es, en lo que cabe bajo el título de una portada: «Asalto, hoy a las 22:00», «Asalto en 12 min». */
	private static String breve(Opcion evento) {
		String que = evento.figura.equals(ASALTO) ? "Asalto" : evento.nombre, cuando = evento.detalle.substring(0, 1).toLowerCase(Locale.ROOT) + evento.detalle.substring(1);
		return cuando.startsWith("empieza en ") ? que + cuando.substring("empieza".length()).replaceAll(", a las .*", "") : que + ", " + cuando.replace(" para empezar", "").replace("está a punto", "a punto");
	}

	/** Primero, a qué se puede jugar. Las tiendas y los lugares van en otra página, {@link #tiendas}, y lo que se hace al otro lado de la muralla, en {@link #fuera}. */
	private static List<Opcion> ciudad(ServerPlayer j) {
		int tiradas = Parcelas.cuenta(j.getUUID()).fichas, busca = SeBusca.buscados().size();
		List<Opcion> eventos = eventos();
		Opcion evento = eventos.stream().filter(o -> o.figura.equals(TORNEO) || o.figura.equals(ASALTO)).findFirst().orElse(null), juego = juego(j);
		// El torneo y el asalto de hoy también se juegan desde ahí.
		String juegos = juego != null ? juego.nombre : evento != null ? breve(evento) : "Partidas en grupo";
		List<Opcion> l = List.of(
			opcion(Forma.PORTADA, "juegos", "tnt", "Juegos del Calvo", juegos, "/juegos").avisa(juego != null ? juego.destaca : enCurso(eventos, TORNEO) || enCurso(eventos, ASALTO)),
			opcion(Forma.PORTADA, "ruleta", "calvoscraft:premio_tragaperras", "Casino", "Mesas, máquinas y carreras", "/casino").enCiudad(j).foto("casino"),
			opcion(Forma.PORTADA, "fiesta", "calvoscraft:fiesta/bola", "Party Club Sahur", "Música y baile", "/fiesta").enCiudad(j).foto("sala_fiestas"),
			opcion(Forma.ESTAMPA, "concurso", "nether_star", "Concurso", Concurso.fase() == Concurso.Fase.VOTAR ? "Vota tu favorita" : Concurso.fase() == Concurso.Fase.CONSTRUIR ? Concurso.tema() : "El lunes, otro tema", "/concurso").avisa(vota(j) || enCurso(eventos, "concurso")),
			opcion(Forma.ESTAMPA, "busca", "target", "Se busca", busca == 0 ? "Nadie por ahora" : busca == 1 ? "Una recompensa" : busca + " recompensas", "/sebusca"),
			opcion(Forma.ESTAMPA, "calvomatica", "calvoscraft:premio_tirada", "Calvomática", tiradas == 0 ? "Premios al azar" : tiradas == 1 ? "Una tirada gratis" : tiradas + " tiradas gratis", "/calvomatica").enCiudad(j).avisa(tiradas > 0),
			opcion(Forma.ESTAMPA, "noria", "lantern", "Noria", "Vistas de la ciudad", "/noria").enCiudad(j),
			puerta(Pestana.TIENDAS, "mercado", "Compras y direcciones"),
			puerta(Pestana.FUERA, "salvaje", "Exploración y tesoros").avisa(fuera(j).stream().anyMatch(o -> o.destaca))
		);
		l.forEach(o -> o.en("Actividades"));
		return l;
	}

	/** Lo que lleva a otra página de la ciudad. */
	private static Opcion puerta(Pestana a, String figura, String detalle) {
		Opcion o = opcion(Forma.PUERTA, figura, a.icono, a.nombre, detalle, "/perfil " + a.clave());
		o.abre = a.clave();
		return o;
	}

	/** Con el modpack, para volver a las actividades. En las demás ventanas basta con la pestaña. */
	private static void vuelta(ServerPlayer j, List<Opcion> l) {
		if (dibuja(j)) {
			Opcion vuelve = opcion(Forma.ARRIBA, "juegos", "tnt", "Actividades", "Vuelve a la página anterior", "/perfil " + Pestana.CIUDAD.clave()).en(l.getLast().seccion);
			vuelve.abre = Pestana.CIUDAD.clave();
			l.add(vuelve);
		}
	}

	/** Lo que hay al otro lado de la muralla. */
	private static List<Opcion> fuera(ServerPlayer j) {
		int[] mundo = Explora.cuantos(j);
		List<Opcion> l = new ArrayList<>(List.of(
			opcion(Forma.PORTADA, "salvaje", "spyglass", "Mundo salvaje", "Viaja a un lugar al azar", "/salvaje"),
			opcion(Forma.PORTADA, "descubre", "compass", "Lugares del mundo", mundo[0] + " de " + mundo[1] + " descubiertos", "/descubrir mundo").foto("mundo"),
			opcion(Forma.PORTADA, "busca", "crossbow", "Noche de caza", Caza.fecha(), "/caza").foto("caza").avisa(enCurso(eventos(), "salvaje")),
			opcion(Forma.ESTAMPA, "mapa_mensaje", "writable_book", "Rumor del día", Rumores.resumen(j), "/rumor").foto("rumor"),
			opcion(Forma.ESTAMPA, "tesoro", "filled_map", "Mapa del tesoro", Tesoros.tiene(j) ? "Sigue la flecha" : "Lo lleva un cabecilla", "/tesoro"),
			opcion(Forma.ESTAMPA, "globo", "chest", "Globo de carga", Carga.queda() ? "Ha aterrizado uno" : "Ahora no hay ninguno", "/globo").avisa(Carga.queda())
		));
		l.forEach(o -> o.en(Pestana.FUERA.nombre));
		vuelta(j, l);
		return l;
	}

	private static List<Opcion> tiendas(ServerPlayer j) {
		int venta = Inmobiliaria.enVenta(null).size();
		List<Opcion> l = new ArrayList<>();
		for (Opcion o : List.of(
			opcion(Forma.LINEA, "mercado", "emerald", "Mercado", "Compra y vende", "/mercado"),
			opcion(Forma.LINEA, "armeria", "iron_sword", "Armería", "Armas y kits", "/armeria"),
			opcion(Forma.LINEA, "arsenal", "calvoscraft:arma/medianoche", "Armas especiales", "Y escudos y aspectos", "/arsenal"),
			opcion(Forma.LINEA, "taller", "anvil", "Taller", "Repara y mejora", "/taller"),
			opcion(Forma.LINEA, "sastreria", "brown_bundle", "Sastrería", "Mochilas y alas", "/sastreria"),
			opcion(Forma.LINEA, "bazar", "calvoscraft:arma/lampara", "Bazar", "Juguetes y rarezas", "/bazar"),
			opcion(Forma.LINEA, "instrumentos", "calvoscraft:arma/electrica", "Musicalvos", "Instrumentos", "/instrumentos"),
			opcion(Forma.LINEA, "comida", "calvoscraft:arma/pizza", "Pizza Calva", "Pizzas y dulces", "/comida"),
			opcion(Forma.LINEA, "venta", "oak_hanging_sign", "Inmobiliaria", venta == 0 ? "Vende tu parcela" : venta + " en venta", "/inmobiliaria")
		)) {
			l.add(o.enCiudad(j).en("Tiendas"));
		}
		for (Opcion o : List.of(
			opcion(Forma.LINEA, "poste", "compass", MenuPostesCerca.TITULO, MenuPostesCerca.resumen(j), "/perfil postes"),
			opcion(Forma.LINEA, "descubre", "filled_map", "Lugares de la ciudad", "Una flecha te guía", "/descubrir ciudad"),
			opcion(Forma.LINEA, "parcela", "spyglass", "Ver parcelas", "Las de los demás", "/parcela pasear")
		)) {
			l.add(o.enCiudad(j).en("Lugares"));
		}
		vuelta(j, l);
		return l;
	}

	private static boolean hay(String comando) {
		return CalvosCraft.servidor().getCommands().getDispatcher().getRoot().getChild(comando) != null;
	}

	/** De alguien que está en línea. Solo dice por dónde anda si son amigos y ninguno se oculta, como en el mapa. */
	static String donde(ServerPlayer j, UUID id) {
		ServerPlayer q = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (q == null || !Amigos.seVen(j, q) || !Amigos.localizable(q, j)) {
			return "En línea";
		}
		var mundo = q.level().dimension();
		// En Bedrock no hay minimapa: se dice a cuánto está.
		return (mundo == Level.NETHER ? "En el Nether" : mundo == Level.END ? "En el End" : Proteccion.ciudad(q) ? "En la ciudad" : "En el mundo salvaje")
			+ (Formularios.usa(j) && mundo == j.level().dimension() ? ", a " + Texto.numero((int) Math.round(j.position().distanceTo(q.position()))) + " bloques" : "");
	}

	/** Primero, las solicitudes que esperan respuesta. */
	private static List<Opcion> amigos(ServerPlayer j) {
		UUID yo = j.getUUID();
		List<Opcion> l = new ArrayList<>();
		List<UUID> todos = Amistades.ordenados(yo), recibidas = List.copyOf(Amistades.recibidas(yo));
		int piden = recibidas.size() > 2 ? 1 : recibidas.size();
		for (UUID id : recibidas.subList(0, piden)) {
			l.add(amigo(Parcelas.nombre(id), "Te ha enviado una solicitud", "/amigos ficha " + id).pulsa("Responder"));
		}
		if (recibidas.size() > piden) {
			l.add(opcion(Forma.FILA, "amigos", "player_head", "Otras " + (recibidas.size() - piden) + " solicitudes", "Esperan tu respuesta", "/amigos").pulsa("Ver"));
		}
		l.forEach(o -> o.destaca = true);
		int quedan = FILAS - l.size(), caben = todos.size() > quedan ? quedan - 1 : quedan;
		for (UUID id : todos.stream().limit(caben).toList()) {
			boolean esta = Amistades.enLinea(yo, id);
			String rango = Rango.nombre(id);
			Opcion o = amigo(Parcelas.nombre(id), (esta ? donde(j, id) : "Sin conexión") + (rango == null ? "" : " · " + rango), "/amigos ficha " + id).pulsa("Opciones");
			o.puesto = esta;
			l.add(o);
		}
		if (l.isEmpty()) {
			l.add(opcion(Forma.FILA, "amigos", "player_head", "Añade a tus amigos", "Envía una solicitud a otro jugador", "/amigos añadir").pulsa("Añadir"));
		} else if (todos.size() > caben) {
			l.add(opcion(Forma.FILA, "amigos", "player_head", "Todos mis amigos", todos.size() + " en total", "/amigos").pulsa("Ver"));
		}
		l.forEach(o -> o.en("Mis amigos"));
		List<Opcion> otros = new ArrayList<>();
		if (!todos.isEmpty() || !Formularios.usa(j)) {
			otros.add(opcion(Forma.AZULEJO, "amigos", "player_head", "Añadir amigo", "Envía una solicitud", "/amigos añadir"));
		}
		if (Formularios.usa(j) && todos.stream().anyMatch(id -> Amistades.enLinea(yo, id))) {
			otros.add(opcion(Forma.AZULEJO, "amigos", "filled_map", "Enviar mi ubicación", "A tus amigos en línea", "/amigos ubicacion"));
		}
		otros.add(opcion(Forma.AZULEJO, Invitados.FIGURA, "writable_book", Invitados.TITULO, Invitados.resumen(yo), Invitados.ABRIR));
		otros.add(opcion(Forma.AZULEJO, "parcela", "oak_fence_gate", "Permisos", "Quién construye contigo", Permisos.ABRIR));
		otros.add(opcion(Forma.AZULEJO, "viaje", "ender_pearl", "Ir con alguien", "O tráelo contigo", "/ir"));
		otros.add(opcion(Forma.AZULEJO, "monedas", "gold_ingot", MenuEnvios.MONEDAS, "A otro jugador", "/pagar"));
		if (hay("correo")) {
			otros.add(opcion(Forma.AZULEJO, "mapa_correo", "writable_book", MenuEnvios.CORREO, "Para quien no está", "/perfil correo"));
		}
		if (hay("gestos")) {
			otros.add(opcion(Forma.AZULEJO, "gestos", "armor_stand", "Gestos", "Saluda o baila", "/gestos"));
		}
		otros.forEach(o -> l.add(o.en("Con otros")));
		return l;
	}

	private static Opcion amigo(String nombre, String detalle, String orden) {
		Opcion o = opcion(Forma.FILA, "amigos", "player_head", nombre, detalle, orden);
		o.cara = nombre;
		return o;
	}

	private static List<Opcion> ajustes(ServerPlayer j) {
		List<Opcion> l = new ArrayList<>(List.of(opcion(Forma.FICHA, "skin", "name_tag", "Mi skin", "Cambia tu aspecto", "/skin")));
		if (!Cuentas.sinContrasena(j)) {
			l.add(opcion(Forma.FICHA, "candado", "tripwire_hook", "Contraseña", "Cámbiala cuando quieras", "/contraseña"));
		}
		l.add(opcion(Forma.FICHA, "cuentas", "lead", "Java y Bedrock", "Una sola partida", "/vincular"));
		if (Bedrock.es(j)) {
			l.add(opcion(Forma.FICHA, "launcher", "nether_star", "La versión de Java", "Desbloquea todo CalvosCraft", "/java"));
		}
		l.forEach(o -> o.en("Mi cuenta"));
		int silenciados = Notificaciones.silenciados(j);
		Opcion notificaciones = opcion(
			Forma.FICHA, "campana", "bell", "Notificaciones",
			Notificaciones.silencio(j) ? "Silencio hasta las " + Notificaciones.hasta(j) : silenciados == 0 ? "Elige las que quieres" : silenciados == 1 ? "Un tipo silenciado" : silenciados + " tipos silenciados", "/perfil notificaciones"
		);
		notificaciones.abre = Pestana.NOTIFICACIONES.clave();
		l.add(notificaciones.en("Avisos y mapa"));
		// A los de Bedrock también los ven sus amigos en el minimapa de Java.
		if (Amigos.conMapa(j) || Bedrock.es(j)) {
			Opcion mapa = opcion(Forma.FICHA, "descubre", "filled_map", "En el mapa", Amigos.oculto(j) ? "Tus amigos no te ven" : "Tus amigos te ven", "/perfil mapa");
			mapa.puesto = !Amigos.oculto(j);
			l.add(mapa.en("Avisos y mapa"));
		}
		String discord = Vinculos.nombre(j.getUUID());
		l.add(opcion(Forma.FICHA, "discord", "writable_book", "Discord", discord != null ? "Vinculado: " + discord : Vinculos.premioPendiente(j.getUUID()) ? "Vincúlalo y gana ¤" + Vinculos.PREMIO : "Entra en nuestro servidor", "/discord").en("Avisos y mapa"));
		for (Opcion o : List.of(
			opcion(Forma.FICHA, "ayuda", "book", "Ayuda", "Primeros pasos y dudas", "/ayuda"),
			opcion(Forma.FICHA, Recetas.FIGURA, "crafting_table", Recetas.TITULO, "Cómo se fabrica cada objeto", "/recetas"),
			opcion(Forma.FICHA, "novedades", "goat_horn", "Novedades", "Qué ha cambiado", "/novedades")
		)) {
			l.add(o.en("Ayuda"));
		}
		if (Administracion.puede(j)) {
			l.add(new Opcion(Forma.PIE, "escudo", "command_block", "Administración", "Solo administradores", Administracion.orden("/admin")));
		}
		return l;
	}

	private static List<Opcion> avisos(ServerPlayer j) {
		return Buzon.de(j.getUUID()).stream().map(r -> {
			return opcion(Forma.FILA, Objects.requireNonNullElse(r.figura, "campana"), "bell", r.titulo, r.detalle + " · " + Buzon.hace(r), r.orden);
		}).toList();
	}

	/** Un interruptor por tipo, con el de Discord al lado si le puede llegar. */
	private static List<Opcion> notificaciones(ServerPlayer j) {
		List<Opcion> l = new ArrayList<>();
		boolean calla = Notificaciones.silencio(j);
		Opcion hora = opcion(Forma.ARRIBA, "campana", "clock", calla ? "Silenciadas hasta las " + Notificaciones.hasta(j) + ". Lo importante llega al chat" : "Elige qué avisos aparecen en tu pantalla", "", "/perfil silencio").pulsa(calla ? "Reactivar" : "Silenciar una hora");
		hora.puesto = !calla;
		l.add(hora);
		for (Notificaciones.Tipo t : Notificaciones.Tipo.values()) {
			Boolean discord = t.discord == null ? null : Vinculos.elegido(j, t.discord);
			if (discord != null) {
				// Va antes que el suyo porque está encima: así es el que recibe el clic.
				Opcion d = opcion(Forma.DENTRO, "discord", "writable_book", "Discord", discord ? "También te avisa Ivy en Discord" : "Ivy no te avisa en Discord", "/perfil aviso " + t.clave() + " discord");
				d.puesto = discord;
				l.add(d);
			}
			Opcion o = opcion(Forma.INTERRUPTOR, t.figura, t.icono, t.nombre, Notificaciones.activado(j, t) ? t.trae : t.calla, "/perfil aviso " + t.clave());
			o.puesto = Notificaciones.activado(j, t);
			l.add(o);
		}
		return l;
	}

	// ---- Lo que solo se pide desde aquí ----

	static void ivy(ServerPlayer j) {
		if (Viajes.enCasa(j)) {
			Seguimiento.buscar(j, "ivy");
		}
	}

	static void mapa(ServerPlayer j) {
		Amigos.ocultar(j, !Amigos.oculto(j));
		volver(j);
	}

	static void silencio(ServerPlayer j) {
		Notificaciones.pausar(j);
		abrir(j, Pestana.NOTIFICACIONES);
	}

	/** Activa o silencia un tipo de avisos. @param discord si es el mensaje privado de Ivy */
	static void aviso(ServerPlayer j, String cual, boolean discord) {
		Notificaciones.cambiar(j, cual, discord);
		abrir(j, Pestana.NOTIFICACIONES);
	}

	/** Dónde están los postes de viaje. Para viajar hay que llegar a uno. */
	static void postes(ServerPlayer j) {
		if (Viajes.enCasa(j)) {
			MenuPostesCerca.abrir(j);
		}
	}
}
