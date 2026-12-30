package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.juego.Partida.Tipo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de /juegos: qué se puede jugar ahora y cómo va la semana. */
final class MenuJuegos {
	private static final int ANCHO = 230, MEDIO = 150;
	private static final int PUESTOS = 3;

	private MenuJuegos() {
	}

	private static Action orden(String comando) {
		return new StaticAction(new ClickEvent.RunCommand(comando));
	}

	static void abrir(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		Partida p = Juegos.actual();
		String ahora;
		if (Juegos.juega(j)) {
			ahora = "&fEstás en &6" + p.tipo.nombre + "&f.\n&7" + p.tipo.reglas;
			botones.add(boton("&cSalir de la partida", "&7Recuperas tu inventario y vuelves a donde estabas", ANCHO, orden("/juegos salir")));
		} else if (Marcador.apagado()) {
			ahora = "&fLos juegos están desactivados por ahora.";
		} else if (p == null) {
			ahora = "&fPartidas cortas en grupo, cada media hora\n&fo cuando tú quieras. Tu inventario queda guardado.";
			for (Tipo k : Tipo.values()) {
				botones.add(boton("&a" + k.nombre, "&f" + k.reglas + (k.conMarca() ? "\n&7También sin compañía, a por el récord" : k.sola() ? "\n&7También sin compañía" : "\n&7Desde dos jugadores"), MEDIO, orden("/juegos convocar " + k.clave())));
			}
		} else if (Juegos.enEspera()) {
			ahora = "&6" + p.tipo.nombre + " &fempieza enseguida.\n&7" + p.tipo.reglas;
			botones.add(Juegos.apuntado(j) ? boton("&cNo participar", null, ANCHO, orden("/juegos salir")) : boton("&a&lParticipar", "&7Tu inventario queda guardado y vuelves a donde estabas", ANCHO, orden("/juegos participar")));
		} else {
			ahora = "&fSe está jugando &6" + p.tipo.nombre + "&f.\n&7" + p.tipo.reglas;
			botones.add(boton("&a&lVer la partida", "&7Desde la grada, con tomates", ANCHO, orden("/juegos participar")));
		}
		if (j.getUUID().equals(Marcador.campeon()) && Caprichos.Clase.TITULO.puesto(j.getUUID()) != Marcador.MAQUINA) {
			botones.add(boton("&dPonerme el título Máquina", "&7Lo tienes hasta el lunes por ganar la semana pasada", ANCHO, orden("/juegos titulo")));
		}
		if (botones.isEmpty()) {
			botones.add(boton("Cerrar", null, 120, null));
			Ventanas.abrir(j, "&6&lJuegos del Calvo", true, DialogAction.CLOSE, List.of(texto(ahora), texto(semana(j))), List.of(), botones, null, 1);
			return;
		}
		Ventanas.abrir(j, "&6&lJuegos del Calvo", true, DialogAction.CLOSE, List.of(texto(ahora), texto(semana(j))), List.of(), botones, boton("Cerrar", null, 100, null), botones.size() > 2 ? 2 : 1);
	}

	private static String semana(ServerPlayer j) {
		UUID yo = j.getUUID();
		List<Map.Entry<UUID, Integer>> l = Marcador.clasificacion();
		StringBuilder s = new StringBuilder("&e&lEsta semana");
		if (l.isEmpty()) {
			s.append("\n&fAún no ha puntuado nadie.");
		}
		boolean salgo = false;
		for (int i = 0; i < Math.min(PUESTOS, l.size()); i++) {
			boolean mio = l.get(i).getKey().equals(yo);
			salgo |= mio;
			s.append("\n").append(mio ? "&a" : "&f").append(i + 1).append(". ").append(Parcelas.nombre(l.get(i).getKey())).append(" &7· &e").append(l.get(i).getValue());
		}
		for (int i = PUESTOS; !salgo && i < l.size(); i++) {
			if (l.get(i).getKey().equals(yo)) {
				s.append("\n&a").append(i + 1).append(". ").append(Parcelas.nombre(yo)).append(" &7· &e").append(l.get(i).getValue());
			}
		}
		s.append("\n&7Premio del lunes: ").append(Marcador.PREMIO).append(" monedas y el título Máquina");
		if (Marcador.campeon() != null) {
			s.append("\n&7Semana pasada: &d").append(Parcelas.nombre(Marcador.campeon()));
		}
		for (Tipo k : Tipo.values()) {
			Marcador.Marca m = k.conMarca() ? Marcador.marca(k.clave()) : null;
			if (m != null) {
				s.append("\n&7Récord de «").append(k.nombre).append("»: &f").append(Parcelas.nombre(m.quien)).append(", ").append(k.medida(m.valor));
			}
		}
		return s.toString();
	}
}
