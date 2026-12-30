package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.jugador;
import static gg.calvos.craft.juego.Ventanas.tabla;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.juego.Partida.Tipo;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de /juegos: qué se puede jugar ahora y cómo va la semana. */
final class MenuJuegos {
	private static final int ANCHO = 230, MEDIO = 150;
	private static final int PUESTOS = 3;
	/** El objeto de cada juego en su tarjeta, por el nombre de su orden. */
	private static final Map<String, String> DIBUJOS = Map.of(
		"calva", "cod", "menu", "wind_charge", "patata", "baked_potato", "creeper", "creeper_head", "dice", "breeze_rod", "brocha", "orange_dye"
	);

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
			ahora = "&fPartidas cortas en grupo, cada hora o cuando tú quieras. Tu inventario queda guardado.\n" + Torneo.anuncio() + "\n" + Asalto.anuncio(j) + "\n" + Caza.anuncio();
			for (Tipo k : Tipo.values()) {
				String falta = Juegos.falta(j, k);
				if (falta != null) {
					botones.add(boton(DIBUJOS.getOrDefault(k.clave(), "tnt"), "&7" + k.nombre + (Bedrock.es(j) ? "" : " &e" + falta), "&fDisponible en &e" + falta, MEDIO, orden("/juegos convocar " + k.clave())));
					continue;
				}
				botones.add(boton(DIBUJOS.getOrDefault(k.clave(), "tnt"), "&a" + k.nombre, "&f" + k.reglas + (k.conMarca() ? "\n&7También sin compañía, a por el récord" : k.sola() ? "\n&7También sin compañía" : "\n&7Desde dos jugadores"), MEDIO, orden("/juegos convocar " + k.clave())));
			}
		} else if (Juegos.enEspera()) {
			ahora = "&6" + p.tipo.nombre + " &fempieza enseguida.\n&7" + p.tipo.reglas;
			botones.add(Juegos.apuntado(j) ? boton("&cNo participar", null, ANCHO, orden("/juegos salir")) : Ventanas.principal(Viajes.estaEnCasa(j) ? boton("&a&lParticipar", "&7Tu inventario queda guardado y vuelves a donde estabas", ANCHO, orden("/juegos participar"))
				: boton("&a&lIr a la ciudad y participar", "&7Espera cinco segundos sin moverte", ANCHO, orden("/juegos participar"))));
		} else {
			ahora = "&fSe está jugando &6" + p.tipo.nombre + "&f.\n&7" + p.tipo.reglas;
			botones.add(Ventanas.principal(boton("&a&lVer la partida", "&7Volando sobre el escenario y con tomates", ANCHO, orden("/juegos participar"))));
		}
		if (j.getUUID().equals(Marcador.campeon()) && Caprichos.Clase.TITULO.puesto(j.getUUID()) != Marcador.MAQUINA) {
			botones.add(boton("name_tag", "&dPonerme el título Máquina", "&7Lo tienes hasta el lunes por ganar la semana pasada", ANCHO, orden("/juegos titulo")));
		}
		List<DialogBody> cuerpo = new ArrayList<>(List.of(texto(ahora)));
		cuerpo.addAll(semana(j));
		if (botones.isEmpty()) {
			botones.add(boton("Cerrar", null, 120, null));
			Ventanas.abrir(j, "&6&lJuegos del Calvo", true, DialogAction.CLOSE, cuerpo, List.of(), botones, null, 1);
			return;
		}
		Ventanas.abrir(j, "&6&lJuegos del Calvo", true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), botones.size() > 2 ? 2 : 1);
	}

	/** Cómo va la clasificación y qué se gana. Con los juegos por elegir, va debajo de ellos. */
	private static List<DialogBody> semana(ServerPlayer j) {
		UUID yo = j.getUUID();
		List<Map.Entry<UUID, Integer>> l = Marcador.clasificacion();
		List<DialogBody> cuerpo = new ArrayList<>();
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (int i = 0; i < l.size(); i++) {
			UUID id = l.get(i).getKey();
			if (i < PUESTOS || id.equals(yo)) {
				filas.add(List.of(Texto.de((i == 0 ? "&6" : id.equals(yo) ? "&a" : "&f") + (i + 1)), jugador(Parcelas.nombre(id)), Texto.de("&e" + l.get(i).getValue())));
			}
		}
		cuerpo.add(texto("&e&lEsta semana\n&7El lunes, quien vaya primero gana " + Marcador.PREMIO + " monedas y el título Máquina." + (filas.isEmpty() ? " Aún no ha puntuado nadie." : "")));
		if (!filas.isEmpty()) {
			cuerpo.add(tabla("Puesto:80,Jugador:300,Puntos", filas));
		}
		List<List<MutableComponent>> marcas = new ArrayList<>();
		if (Marcador.campeon() != null) {
			marcas.add(List.of(jugador(Parcelas.nombre(Marcador.campeon())), Texto.de("&fVictoria de la semana pasada")));
		}
		for (Tipo k : Tipo.values()) {
			Marcador.Marca m = k.conMarca() ? Marcador.marca(k.clave()) : null;
			if (m != null) {
				marcas.add(List.of(jugador(Parcelas.nombre(m.quien)), Texto.de("&f" + k.nombre + ": &e" + k.medida(m.valor))));
			}
		}
		if (!marcas.isEmpty()) {
			cuerpo.add(tabla("Récords:240,Marca", marcas));
		}
		return cuerpo.stream().map(Ventanas::despues).toList();
	}
}
