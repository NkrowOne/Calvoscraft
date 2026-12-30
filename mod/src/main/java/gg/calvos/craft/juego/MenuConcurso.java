package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.deJugador;
import static gg.calvos.craft.juego.Ventanas.jugador;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.tabla;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de /concurso: el tema, lo que toca hacer ahora y las obras. */
final class MenuConcurso {
	static final String TITULO = "Concurso de construcción";
	private static final int ANCHO = 230, MEDIO = 150;
	/** Las obras que caben sin que la ventana se haga interminable. */
	private static final int OBRAS = 24;

	private MenuConcurso() {
	}

	static void abrir(ServerPlayer j) {
		List<ActionButton> botones = new ArrayList<>();
		String ahora = switch (Concurso.fase()) {
			case CONSTRUIR -> construir(j, botones);
			case VOTAR -> votar(j, botones);
			case CERRADO -> "&fEl concurso de esta semana ha terminado. El lunes habrá un tema nuevo.";
		};
		int grandes = botones.size();
		obras(j, botones);
		List<DialogBody> cuerpo = new ArrayList<>(List.of(texto(ahora)));
		cuerpo.addAll(ultimo());
		for (Integer n : Concurso.laureadas()) {
			if (Concurso.fase() != Concurso.Fase.VOTAR) {
				botones.add(grandes++, boton("nether_star", "&6Ver la obra de la semana", "&7Parcela " + n, ANCHO, orden("/concurso visitar " + n)));
			}
		}
		if (botones.isEmpty()) {
			Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), List.of(boton("Cerrar", null, 120, null)), null, 1);
			return;
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), botones.size() > 4 ? 2 : 1);
	}

	private static String construir(ServerPlayer j, List<ActionButton> botones) {
		UUID yo = j.getUUID();
		Plano.Parcela mia = Concurso.presentada(yo);
		String que = "&fTema de esta semana: &6" + Concurso.tema() + "\n";
		if (mia != null) {
			botones.add(boton("barrier", "&cRetirar mi obra", "&7Parcela " + mia.id(), ANCHO, orden("/concurso retirar")));
			que += "&aTu parcela " + mia.id() + " participa. &fPuedes seguir construyendo. La votación empieza el domingo a las &e" + Concurso.desde() + "&f.";
		} else {
			que += "&fConstrúyelo en tu parcela y preséntala antes del domingo a las &e" + Concurso.desde() + "&f. Después, todos visitan las obras y votan.";
		}
		List<Plano.Parcela> mias = Parcelas.de(yo);
		for (Plano.Parcela p : mias) {
			if (p != mia) {
				ActionButton b = boton("grass_block", "&a&l" + (mia != null ? "Cambiar a mi parcela " : "Presentar mi parcela ") + (mias.size() > 1 ? p.tamano().nombre : ""), "&7Parcela " + p.id(), ANCHO, orden("/concurso presentar " + p.id()));
				botones.add(mia == null ? principal(b) : b);
			}
		}
		if (mias.isEmpty()) {
			botones.add(principal(boton("grass_block", "&a&lReclamar mi parcela", "&7La primera es gratuita", ANCHO, orden("/parcela"))));
		}
		return que + "\n&fPremio: &e" + Concurso.PREMIOS[0] + " monedas &fy el cartel de &6Obra de la semana&f.";
	}

	private static String votar(ServerPlayer j, List<ActionButton> botones) {
		ActionButton b = voto(j, Concurso.visitando(j), ANCHO);
		if (b != null) {
			botones.add(b);
		}
		UUID voto = Concurso.voto(j.getUUID());
		return "&fTema: &6" + Concurso.tema() + "\n&fVisita las obras y vota tu favorita antes de las &e" + Concurso.hasta() + "&f."
			+ (voto == null ? "" : "\n&fHas votado la obra de &e" + Parcelas.nombre(voto) + "&f. Puedes cambiar tu voto.");
	}

	/** El botón para votar esa parcela, o null si no se puede. También sale al hacer clic en la placa de su entrada. */
	static ActionButton voto(ServerPlayer j, Plano.Parcela p, int ancho) {
		UUID autor = p == null || Concurso.fase() != Concurso.Fase.VOTAR ? null : Concurso.autor(p);
		if (autor == null || Parcelas.puede(p.id(), j.getUUID()) || autor.equals(Concurso.voto(j.getUUID()))) {
			return null;
		}
		return principal(boton("nether_star", "&a&lVotar la obra de " + Parcelas.nombre(autor), "&7Solo puedes votar una. Puedes cambiar tu voto", ancho, orden("/concurso votar " + p.id())));
	}

	/** Una por botón, para ir a verlas. */
	private static void obras(ServerPlayer j, List<ActionButton> botones) {
		UUID yo = j.getUUID();
		if (Concurso.fase() == Concurso.Fase.CERRADO) {
			return;
		}
		for (Map.Entry<UUID, Plano.Parcela> e : Concurso.recorrido(yo).stream().limit(OBRAS).toList()) {
			UUID id = e.getKey();
			String nombre = Parcelas.nombre(id);
			botones.add(deJugador(
				nombre, "&f" + nombre + (id.equals(yo) ? " &7· Tu obra" : id.equals(Concurso.voto(yo)) ? " &a· Tu voto" : ""), "&7Visitar la parcela " + e.getValue().id(), MEDIO, orden("/concurso visitar " + e.getValue().id())
			));
		}
	}

	private static List<DialogBody> ultimo() {
		List<Concurso.Puesto> l = Concurso.ultimo();
		if (l.isEmpty() || Concurso.fase() == Concurso.Fase.VOTAR) {
			return List.of();
		}
		List<List<MutableComponent>> filas = new ArrayList<>();
		for (Concurso.Puesto x : l.stream().limit(5).toList()) {
			filas.add(List.of(Texto.de((x.puesto == 1 ? "&6" : "&f") + x.puesto), jugador(Parcelas.nombre(x.quien)), Texto.de("&e" + x.votos)));
		}
		return List.<DialogBody>of(texto("&e&lÚltimo concurso\n&7Tema: " + Concurso.temaUltimo()), tabla("Puesto:80,Jugador:300,Votos", filas)).stream().map(Ventanas::despues).toList();
	}
}
