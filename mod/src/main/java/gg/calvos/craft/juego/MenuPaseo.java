package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.discreto;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de /parcela pasear: qué parcelas se quieren ver y, durante el paseo, la siguiente. */
final class MenuPaseo {
	static final String TITULO = "Ver parcelas";
	private static final int ANCHO = 220;

	private MenuPaseo() {
	}

	static void abrir(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		Plano.Parcela aqui = Paseo.paseando(j);
		Paseo.Ruta ruta = Paseo.ruta(j);
		boolean sigue = aqui != null && !ruta.ultima();
		if (sigue) {
			botones.add(principal(boton("compass", "&a&lSiguiente parcela", "&7Vas por la " + ruta.cual(), ANCHO, orden("/parcela pasear siguiente"))));
		}
		ActionButton gusta = aqui == null ? null : gusta(j, aqui, ANCHO);
		if (gusta != null) {
			botones.add(gusta);
		}
		boolean hay = false;
		for (Paseo.Clase c : Paseo.Clase.values()) {
			int n = Paseo.parcelas(j, c).size();
			if (n > 0) {
				ActionButton b = boton(c.icono, c.nombre, "&7" + (n == 1 ? "Una parcela" : n + " parcelas"), ANCHO, orden("/parcela pasear " + c.clave()));
				botones.add(sigue ? discreto(b) : !hay ? principal(b) : b);
				hay = true;
			}
		}
		if (botones.isEmpty()) {
			botones.add(boton("grass_block", "Mis parcelas", "&7Las que tienes y la siguiente", ANCHO, orden("/parcela lista")));
		}
		Ventanas.abrir(
			j, "&l" + TITULO, true, DialogAction.CLOSE,
			List.of(texto(aqui != null ? "&fEstás en la parcela de &e" + Parcelas.nombre(Parcelas.titulo(aqui.id()).dueno) + "&f, " + ruta.cual() + "."
				: hay ? "&fVisita lo que han construido otros jugadores. Irás de una parcela a otra." : "&fTodavía no hay parcelas construidas que visitar.")),
			List.of(), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	/** El de «Me gusta» de esa parcela, o null si no le toca. También sale al hacer clic en la placa de su entrada. */
	static ActionButton gusta(ServerPlayer j, Plano.Parcela p, int ancho) {
		if (Paseo.leGusta(j, p)) {
			return discreto(boton("sunflower", "Quitar «Me gusta»", null, ancho, orden("/parcela gusta " + p.id() + " quitar")));
		}
		return Paseo.opina(j, p) ? boton("sunflower", "&eMe gusta", "&7Se lo contaremos a su dueño", ancho, orden("/parcela gusta " + p.id())) : null;
	}
}
