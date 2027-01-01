package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;

/** Enviar monedas o un correo a otro jugador sin escribir el comando: primero se elige a quién y después, cuánto o qué. */
final class MenuEnvios {
	static final String MONEDAS = "Enviar monedas", CORREO = "Correo", ESCRIBIR = "Escribir un correo";
	/** Lo que admite un comando, con margen para el nombre. */
	private static final int LARGO = 200;

	private static final Buscador.Uso PAGAR = Buscador.uso(new Buscador.Uso(
		"monedas", MONEDAS, "¿A quién quieres enviar monedas?", "/pagar %s", MenuEnvios::cercanos,
		h -> Antiguedad.cumple(h.id()) ? h.cuenta() + (h.enLinea() ? " · En línea" : "") : "Todavía no puede recibir monedas", null
	));
	private static final Buscador.Uso ESCRIBE = Buscador.uso(new Buscador.Uso(
		"correo", ESCRIBIR, "¿A quién quieres escribir?", "/perfil correo %s", MenuEnvios::cercanos,
		h -> h.cuenta() + (h.enLinea() ? " · En línea" : " · Lo leerá cuando entre"), "/perfil correo"
	));

	private MenuEnvios() {
	}

	/** Sus amigos y, después, los demás que están en línea. */
	private static Stream<UUID> cercanos(ServerPlayer j) {
		return Stream.concat(Amistades.ordenados(j.getUUID()).stream(), Ventanas.conectados(j).stream().map(Parcelas::buscar).filter(Objects::nonNull));
	}

	/** {@code /pagar}, {@code /pagar Ana}. @param escrito a quién, o null si aún no lo ha elegido */
	static void pagar(ServerPlayer j, String escrito) {
		if (!Antiguedad.cumple(j.getUUID())) {
			j.sendSystemMessage(Texto.aviso("&fTodavía no puedes enviar monedas. Podrás hacerlo &e" + Antiguedad.plazo(j.getUUID(), true) + "&f."));
			return;
		}
		UUID elegido = escrito == null ? null : Buscador.elegido(escrito);
		if (elegido == null) {
			Buscador.abrir(j, PAGAR, escrito == null ? "" : escrito, null);
			return;
		}
		UUID id = Cuentas.titular(elegido);
		int quedan = Comandos.ENVIAR_AL_DIA - Parcelas.enviadoHoy(j.getUUID());
		String n = Parcelas.nombre(id), impide = id.equals(j.getUUID()) ? "No puedes enviarte monedas. Elige a otro jugador."
			: !Antiguedad.cumple(id) ? n + " todavía no puede recibir monedas. Podrá hacerlo " + Antiguedad.plazo(id, false) + "."
			: quedan <= 0 ? "Hoy ya no puedes enviar más monedas." : null;
		if (impide != null) {
			Buscador.abrir(j, PAGAR, "", impide);
			return;
		}
		Ventanas.abrir(
			j, "&l" + MONEDAS, true, DialogAction.CLOSE,
			List.of(Ventanas.saldo(j), texto("&f¿Cuántas monedas quieres enviar a &e" + n + "&f? Hoy puedes enviar hasta &e¤" + quedan + "&f.")),
			List.of(Ventanas.campo("cuantas", "Cantidad", 7)),
			List.of(principal(boton("gold_ingot", "&a&lEnviar", null, 220, Ventanas.plantilla("pagar " + id + " $(cuantas)")))), boton("Volver", null, 100, orden("/pagar")), 1
		);
	}

	/** {@code /perfil correo}: los mensajes para quien no está conectado. */
	static void correo(ServerPlayer j) {
		Ventanas.abrir(
			j, "&l" + CORREO, true, DialogAction.CLOSE, List.of(texto("&fEscribe a un jugador aunque no esté conectado: recibirá tu mensaje al entrar.")), List.of(),
			List.of(
				principal(boton("writable_book", ESCRIBIR, null, 220, orden("/perfil correo escribir"))),
				boton("book", "Leer los recibidos", "&7Aparecen en el chat", 220, orden("/correo"))
			), boton("Cerrar", null, 100, null), 1
		);
	}

	/** @param escrito a quién, o null si aún no lo ha elegido */
	static void escribir(ServerPlayer j, String escrito) {
		UUID elegido = escrito == null ? null : Buscador.elegido(escrito);
		if (elegido == null || Cuentas.titular(elegido).equals(j.getUUID())) {
			Buscador.abrir(j, ESCRIBE, elegido != null || escrito == null ? "" : escrito, elegido == null ? null : "No puedes escribirte un correo. Elige a otro jugador.");
			return;
		}
		UUID id = Cuentas.titular(elegido);
		Ventanas.abrir(
			j, "&l" + ESCRIBIR, true, DialogAction.CLOSE, List.of(texto("&fPara &e" + Parcelas.nombre(id) + "&f.")), List.of(Ventanas.campo("mensaje", "Mensaje", LARGO)),
			List.of(principal(boton("writable_book", "&a&lEnviar", null, 220, Ventanas.plantilla("perfil correo " + id + " $(mensaje)")))), boton("Volver", null, 100, orden("/perfil correo escribir")), 1
		);
	}

	static void enviar(ServerPlayer j, String quien, String mensaje) {
		UUID id = Buscador.elegido(quien);
		// Las ventanas protegen con barras las comillas que se escriben en ellas.
		String t = mensaje.replaceAll("\\\\(.)", "$1").strip();
		if (id == null || t.isEmpty()) {
			escribir(j, quien);
		} else {
			Nombres.hacer(j, "mail send " + Parcelas.nombre(Cuentas.titular(id)) + " " + t);
		}
	}
}
