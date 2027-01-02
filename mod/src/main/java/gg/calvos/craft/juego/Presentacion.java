package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** Lo que cuenta Ivy a quien llega nuevo, la primera vez que hace clic en ella: tres ventanas cortas. En la última pone el primer sello del pasaporte (ver Recorrido) y ofrece la parcela. */
public final class Presentacion {
	static final Identifier BOTON = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "presentacion");
	private static final int PAGINAS = 3;
	/** Quienes han hecho clic en ella desde que han entrado: solo a ellos les valen los botones. */
	private static final Set<UUID> HABLANDO = new HashSet<>();

	private Presentacion() {
	}

	/** Si aún no tiene el sello de haberla conocido. */
	private static boolean nuevo(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).recorrido && !Recorrido.tiene(j.getUUID(), Recorrido.Sello.IVY);
	}

	/** @return si Ivy se ha presentado; si no, que atienda como siempre */
	public static boolean empezar(ServerPlayer j) {
		if (!nuevo(j)) {
			return false;
		}
		// El regalo se da aquí y no al pulsar: así solo lo recibe quien ha ido a verla.
		Economia.Recibo r = Economia.recoger(j);
		if (r != null) {
			MenuIvy.apuntar(j, r);
		}
		HABLANDO.add(j.getUUID());
		primera(j, r);
		return true;
	}

	static void pulsar(ServerPlayer j, CompoundTag t) {
		if (!HABLANDO.contains(j.getUUID())) {
			return;
		}
		switch (t.getIntOr("pagina", 0)) {
			case 1 -> primera(j, null);
			case 2 -> segunda(j);
			case 3 -> tercera(j);
			default -> {
			}
		}
	}

	static void salir(UUID id) {
		HABLANDO.remove(id);
	}

	private static Action pagina(int n) {
		CompoundTag t = new CompoundTag();
		t.putInt("pagina", n);
		return new CustomAll(BOTON, Optional.of(t));
	}

	private static void ventana(ServerPlayer j, int n, List<DialogBody> cuerpo, List<ActionButton> botones) {
		List<ActionButton> todos = new ArrayList<>(botones);
		if (n < PAGINAS) {
			todos.add(Ventanas.principal(Ventanas.boton("&a&lSiguiente", null, 220, pagina(n + 1))));
		}
		Ventanas.abrir(
			j, "&lIvy · " + n + " de " + PAGINAS, true, DialogAction.CLOSE, cuerpo, List.of(), todos,
			n == 1 ? Ventanas.boton("Cerrar", null, 100, null) : Ventanas.con(Ventanas.boton("Volver", null, 100, pagina(n - 1)), Camino.FIJA), 1
		);
	}

	private static void primera(ServerPlayer j, Economia.Recibo r) {
		ventana(j, 1, List.of(
			Ventanas.texto("&f¡Hola, &b" + j.getGameProfile().name() + "&f! Soy Ivy, la anfitriona de la plaza.\n&fTe cuento lo que puedes hacer aquí."),
			Novedades.apartado("chest;dibujo=regalo;fondo=ivy", r != null ? "Tu primer regalo" : "Un regalo cada día", List.of(
				r != null ? MenuIvy.lista(r) + "&f." : "Ya tienes el de hoy.",
				"Si me visitas todos los días, la recompensa es mejor."
			))
		), List.of());
	}

	private static void segunda(ServerPlayer j) {
		ventana(j, 2, List.of(
			Ventanas.texto("&fEste es tu &bpasaporte&f: doce planes para conocer la ciudad.\n&fCada uno te deja un sello."),
			Novedades.apartado("calvoscraft:premio_monedas;fondo=pasaporte", "Doce sellos, ¤" + Recorrido.PAGA + " por cada uno", List.of(
				"Consíguelos en el orden que quieras.",
				"Te propongo el siguiente y te guío hasta él."
			)),
			Novedades.apartado("calvoscraft:arma/trompeta;fondo=lola", "Para empezar, una trompeta", List.of(
				"Lola te presta la suya en Musicalvos.",
				"Devuélvesela y te hará un descuento de &e¤" + Trompeta.DESCUENTO + "&f."
			))
		), List.of());
	}

	private static void tercera(ServerPlayer j) {
		Parcelas.cambiar(j.getUUID(), c -> c.guia = 0);
		Recorrido.hecho(j, Recorrido.Sello.IVY);
		boolean tiene = !Parcelas.de(j.getUUID()).isEmpty();
		Plano.Tamano t = tiene ? null : Parcelas.siguiente(j.getUUID());
		ventana(j, 3, List.of(
			Ventanas.texto(tiene ? "&fYa tienes tu parcela. Ahora, la ciudad es tuya." : "&fY ahora, un sitio solo para ti. La primera parcela es &agratuita&f."),
			Novedades.apartado("grass_block;dibujo=parcela;fondo=parcela", "Tu parcela" + (t == null ? "" : " de " + Ventanas.medida(t)), List.of(
				"Abre su baúl morado y construye en modo creativo.",
				"Escribe &e/parcela &fpara volver a ella cuando quieras."
			)),
			Novedades.apartado("writable_book;dibujo=ivy", "¿Tienes dudas?", List.of("Escribe &e/ivy &fy tu pregunta. Respondo desde cualquier lugar."))
		), tiene ? List.of(
			Ventanas.principal(Ventanas.boton("book", "&a&lVer mi pasaporte", "&7Elige el siguiente plan", 220, Ventanas.orden("/pasaporte")))
		) : List.of(
			Ventanas.principal(Ventanas.boton("grass_block", "&a&lReclamar mi parcela", "&7Es gratuita y te acompaño hasta ella", 220, Ventanas.orden("/parcela"))),
			Ventanas.boton("oak_sign", "&eVer otras parcelas", "&7Visítalas antes de elegir", 220, Ventanas.orden("/parcela libres")),
			Ventanas.discreto(Ventanas.boton("Más tarde", null, 220, Ventanas.orden("/pasaporte luego parcela")))
		));
	}
}
