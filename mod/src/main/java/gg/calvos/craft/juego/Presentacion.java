package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** Lo que cuenta Ivy a quien llega nuevo, la primera vez que hace clic en ella: tres ventanas cortas, y la última le da su parcela. */
public final class Presentacion {
	static final Identifier BOTON = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "presentacion");
	private static final int PAGINAS = 3;

	private Presentacion() {
	}

	/** Solo a quien está con los primeros pasos y aún no tiene parcela. */
	private static boolean nuevo(ServerPlayer j) {
		return Seguimiento.estrena(j) && Parcelas.de(j.getUUID()).isEmpty();
	}

	/** @return si Ivy se ha presentado; si no, que atienda como siempre */
	public static boolean empezar(ServerPlayer j) {
		if (!nuevo(j) || Seguimiento.dado(j, Seguimiento.IVY)) {
			return false;
		}
		// El regalo se da aquí y no al pulsar: así solo lo recibe quien ha ido a verla.
		Economia.Recibo r = Economia.recoger(j);
		if (r != null) {
			MenuIvy.apuntar(j, r);
		}
		primera(j, r);
		return true;
	}

	static void pulsar(ServerPlayer j, CompoundTag t) {
		if (!nuevo(j)) {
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
			n == 1 ? Ventanas.boton("Cerrar", null, 100, null) : Ventanas.boton("Volver", null, 100, pagina(n - 1)), 1
		);
	}

	private static void primera(ServerPlayer j, Economia.Recibo r) {
		ventana(j, 1, List.of(
			Ventanas.texto("&f¡Hola, &b" + j.getGameProfile().name() + "&f! Soy Ivy, la anfitriona de la plaza.\n&fTe explico los primeros pasos y te entrego tu parcela."),
			Novedades.apartado("chest;dibujo=regalo;fondo=ivy", r != null ? "Tu primer regalo" : "Un regalo cada día", List.of(
				r != null ? MenuIvy.lista(r) + "&f." : "Ya tienes el de hoy.",
				"Si me visitas todos los días, la recompensa es mejor."
			))
		), List.of());
	}

	private static void segunda(ServerPlayer j) {
		ventana(j, 2, List.of(
			Ventanas.texto("&fLa muralla separa dos zonas muy distintas."),
			Novedades.apartado("bell;dibujo=poste;fondo=poste", "Dentro, la ciudad", List.of(
				"Aquí ningún jugador puede atacarte.",
				"Cumple las misiones de los vecinos y ganarás monedas."
			)),
			Novedades.apartado("iron_sword;dibujo=salvaje;fondo=salvaje", "Fuera, el mundo salvaje", List.of(
				"Escribe &e/salvaje &fpara explorar y conseguir materiales.",
				"Hay monstruos, y otros jugadores pueden atacarte."
			))
		), List.of());
	}

	private static void tercera(ServerPlayer j) {
		Seguimiento.paso(j, Seguimiento.IVY);
		Plano.Tamano t = Parcelas.siguiente(j.getUUID());
		ventana(j, 3, List.of(
			Ventanas.texto("&fYa solo te falta tu parcela. La primera es &agratuita&f."),
			Novedades.apartado("grass_block;dibujo=parcela;fondo=parcela", "Tu parcela" + (t == null ? "" : " de " + Ventanas.medida(t)), List.of(
				"Abre su baúl morado y construye en modo creativo.",
				"Escribe &e/parcela &fpara volver a ella cuando quieras."
			)),
			Novedades.apartado("writable_book;dibujo=ivy", "¿Tienes dudas?", List.of("Escribe &e/ivy &fy tu pregunta. Respondo desde cualquier lugar."))
		), List.of(
			Ventanas.principal(Ventanas.boton("grass_block", "&a&lReclamar mi parcela", "&7Es gratuita y te acompaño hasta ella", 220, Ventanas.orden("/parcela"))),
			Ventanas.boton("oak_sign", "&eVer otras parcelas", "&7Visítalas antes de elegir", 220, Ventanas.orden("/parcela libres"))
		));
	}
}
