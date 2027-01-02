package gg.calvos.craft.juego;

import gg.calvos.craft.Marca;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.juego.Coleccion.Accion;
import gg.calvos.craft.juego.Coleccion.Apartado;
import gg.calvos.craft.juego.Coleccion.Grupo;
import gg.calvos.craft.juego.Coleccion.Pieza;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;

/**
 * Las auras para quien lleva el modpack: su propio personaje con la elegida puesta y, al lado, las dieciocho (cliente/AurasPropias.java).
 * Los demás las tienen en «Mi colección» ({@link MenuColeccion}). Qué tiene cada uno y qué pasa al elegirla lo dice {@link Coleccion}.
 */
final class VentanaAuras {
	private VentanaAuras() {
	}

	static boolean usa(ServerPlayer j) {
		return Modpack.de(j) == Modpack.Estado.AL_DIA;
	}

	/** @param elegida la que se ve al abrir, o null para la que lleva. @param dice lo que se contesta a lo último que ha hecho, o null */
	static void abrir(ServerPlayer j, String elegida, String dice) {
		int monedas = Parcelas.cuenta(j.getUUID()).monedas;
		List<ActionButton> botones = new ArrayList<>();
		for (Grupo g : Apartado.AURAS.grupos(j)) {
			for (Pieza p : g.piezas()) {
				Accion a = p.accion();
				boolean falta = a.precio() > monedas;
				String marca = "aura=" + p.clave() + ";familia=" + g.nombre() + ";color=" + p.color() + ";estado=" + p.estado().name() + ";pie=" + p.pie() + ";texto=" + (falta ? Compras.leFaltan(j, a.precio()) : a.texto())
					+ (falta ? ";falta" : "") + (a.precio() >= Compras.CARO || a.pregunta() != null ? ";confirma=" + (a.precio() > 0 ? "¤" + Texto.numero(a.precio()) : "") : "");
				botones.add(Ventanas.con(Ventanas.boton(p.nombre(), p.que(), 100, Ventanas.orden("/perfil auras " + p.clave() + " elegir")), marca));
			}
		}
		botones.add(Ventanas.con(Ventanas.boton("Usar esta aura", null, 100, Ventanas.orden("/perfil auras")), "hacer"));
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&lAuras"), "v=1;auras=" + (elegida == null ? "" : elegida) + ";monedas=" + monedas + (dice == null ? "" : ";dice=" + dice)), true, DialogAction.CLOSE, List.of(), List.of(), botones,
			Ventanas.boton("Volver", null, 100, Ventanas.orden("/perfil coleccion")), 3
		);
	}

	/** El botón grande de esa aura: ponérsela, quitársela, comprarla o ir a donde se consigue. Se decide con lo que tiene ahora. */
	static void elegir(ServerPlayer j, String clave) {
		Accion a = Apartado.AURAS.grupos(j).stream().flatMap(g -> g.piezas().stream()).filter(p -> p.clave().equals(clave)).map(Pieza::accion).findFirst().orElse(null);
		if (a == null) {
			return;
		}
		if (a.irse() != null) {
			a.irse().accept(j);
			return;
		}
		String dice = null;
		if (a.precio() > Parcelas.cuenta(j.getUUID()).monedas) {
			dice = Compras.faltan(j, a.precio());
		} else if (a.hacer() != null) {
			dice = a.hacer().apply(j);
			if (!a.directa()) {
				Compras.sonar(j, dice != null);
			}
		}
		if (usa(j)) {
			abrir(j, clave, dice);
		} else if (dice != null) {
			j.sendSystemMessage(Texto.aviso("&f" + dice));
		}
	}
}
