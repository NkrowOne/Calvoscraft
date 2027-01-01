package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.deJugador;
import static gg.calvos.craft.juego.Ventanas.discreto;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.ciudad.Plano;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;

/** La ventana de /concurso: el tema, lo que toca hacer ahora y las obras. */
final class MenuConcurso {
	static final String TITULO = "Concurso de construcción", ULTIMO = "Último concurso";
	/** Tres por fila: caben en la ventana más estrecha de Minecraft. */
	private static final int ANCHO = 126;
	/** Las obras que caben sin que la ventana se haga interminable. */
	private static final int OBRAS = 24;

	private MenuConcurso() {
	}

	static void abrir(ServerPlayer j) {
		Concurso.interesa(j);
		List<DialogBody> cuerpo = new ArrayList<>();
		List<ActionButton> botones = new ArrayList<>();
		switch (Concurso.fase()) {
			case CONSTRUIR -> construir(j, cuerpo, botones);
			case VOTAR -> votar(j, cuerpo, botones);
			case CERRADO -> cuerpo.add(texto("&fEl lunes habrá un tema nuevo."));
		}
		int columnas = Math.clamp(botones.size(), 1, 3);
		if (Concurso.fase() == Concurso.Fase.CONSTRUIR && Concurso.presentada(j.getUUID()) != null) {
			botones.add(discreto(boton("barrier", "&cRetirar mi obra", "&7Dejas de participar esta semana", ANCHO, orden("/concurso retirar"))));
		}
		if (!Concurso.ultimo().isEmpty() && Concurso.fase() != Concurso.Fase.VOTAR) {
			botones.add(discreto(boton("nether_star", ULTIMO, "&7Quién ganó y con qué obra", ANCHO, orden("/concurso ultimo"))));
		}
		if (botones.isEmpty()) {
			Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), List.of(boton("Cerrar", null, 120, null)), null, 1);
			return;
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, cuerpo, List.of(), botones, boton("Cerrar", null, 100, null), columnas);
	}

	/** Un solo paso cada vez: conseguir parcela, presentarla o seguir construyendo. */
	private static void construir(ServerPlayer j, List<DialogBody> cuerpo, List<ActionButton> botones) {
		UUID yo = j.getUUID();
		Plano.Parcela mia = Concurso.presentada(yo);
		List<Plano.Parcela> mias = Parcelas.de(yo);
		boolean puede = Economia.veterano(j);
		cuerpo.add(texto(mia != null ? "&aYa participas.&f Sigue construyendo hasta la votación."
			: mias.isEmpty() ? "&fConsigue una parcela para participar." + (puede ? "" : " Podrás presentar tu obra tras " + Economia.HORAS + " horas de juego.")
			: puede ? "&fConstruye el tema en tu parcela y preséntala. Ganas &e" + Concurso.premio() + "&f."
			: "&fConstruye el tema en tu parcela. Podrás presentarla tras " + Economia.HORAS + " horas de juego."));
		if (mia == null && puede) {
			cuerpo.add(texto("&fTambién puedes ayudar en la obra de quien te haya dado permiso y ganar &e¤" + Concurso.AYUDAR + "&f."));
		}
		cuerpo.add(Ventanas.cifras(
			new Ventanas.Cifra("Tema", Concurso.tema().replaceAll("[«»]", "")), new Ventanas.Cifra("Votación", Concurso.cuando()), new Ventanas.Cifra("Tu obra", mia == null ? "Sin presentar" : "Parcela " + mia.id()).con("concurso")
		));
		if (mia != null) {
			botones.add(principal(boton("oak_door", "&a&lIr a mi obra", "&7Parcela " + mia.id(), ANCHO, orden("/concurso visitar " + mia.id()))));
		} else if (mias.isEmpty()) {
			botones.add(principal(boton("grass_block", "&a&lReclamar mi parcela", "&7La primera es gratuita", ANCHO, orden("/parcela"))));
		}
		for (Plano.Parcela p : mias) {
			if (p != mia && puede) {
				String cual = mias.size() > 1 ? "la parcela " + p.id() : "mi obra";
				ActionButton b = boton("grass_block", mia == null ? "&a&lPresentar " + cual : "Presentar " + cual, mia == null ? "&7Primer premio: ¤" + Concurso.PREMIOS[0] : "&7En lugar de la parcela " + mia.id(), ANCHO, orden("/concurso presentar " + p.id()));
				botones.add(mia == null && botones.isEmpty() ? principal(b) : b);
			}
		}
		obras(j, botones);
	}

	private static void votar(ServerPlayer j, List<DialogBody> cuerpo, List<ActionButton> botones) {
		UUID yo = j.getUUID(), voto = Concurso.voto(yo);
		boolean puede = Concurso.puedeVotar(j);
		ActionButton aqui = voto(j, Concurso.visitando(j), ANCHO);
		cuerpo.add(texto(voto != null ? "&aYa has votado.&f Puedes cambiar tu voto." : aqui != null ? "&f¿Te gusta esta obra? Vótala o visita otra." : puede ? "&fVisita las obras y vota junto a tu favorita. Ganas &e¤" + Concurso.VOTAR + "&f." : "&fVisita las obras de esta semana."));
		cuerpo.add(Ventanas.cifras(
			new Ventanas.Cifra("Tema", Concurso.tema().replaceAll("[«»]", "")), new Ventanas.Cifra("Termina", Concurso.hasta()),
			voto == null ? new Ventanas.Cifra("Tu voto", "Pendiente") : new Ventanas.Cifra("Tu voto", Parcelas.nombre(voto), true)
		));
		if (aqui != null) {
			botones.add(aqui);
		}
		obras(j, botones);
	}

	/** El botón para votar esa parcela, o null si no se puede. También sale al hacer clic en la placa de su entrada. */
	static ActionButton voto(ServerPlayer j, Plano.Parcela p, int ancho) {
		UUID autor = p == null || Concurso.fase() != Concurso.Fase.VOTAR ? null : Concurso.autor(p);
		if (autor == null || Concurso.construye(p, j.getUUID()) || autor.equals(Concurso.voto(j.getUUID()))) {
			return null;
		}
		return principal(boton("nether_star", "&a&lVotar esta obra", "&7La ha construido " + Parcelas.nombre(autor), ancho, orden("/concurso votar " + p.id())));
	}

	/** Una por botón, para ir a verlas. */
	private static void obras(ServerPlayer j, List<ActionButton> botones) {
		UUID yo = j.getUUID();
		for (Map.Entry<UUID, Plano.Parcela> e : Concurso.recorrido(yo).stream().limit(OBRAS).toList()) {
			UUID id = e.getKey();
			boolean suya = id.equals(yo);
			if (suya && Concurso.fase() == Concurso.Fase.CONSTRUIR) {
				continue; // Ya está arriba.
			}
			String nombre = Parcelas.nombre(id);
			botones.add(deJugador(nombre, "&f" + nombre, suya ? "&7Tu obra" : id.equals(Concurso.voto(yo)) ? "&aTu voto" : "&7Visitar su obra", ANCHO, orden("/concurso visitar " + e.getValue().id())));
		}
	}

	/** Quién ganó el anterior. */
	static void ultimo(ServerPlayer j) {
		List<Concurso.Puesto> l = Concurso.ultimo();
		if (l.isEmpty()) {
			abrir(j);
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		Concurso.laureadas().forEach(n -> botones.add(boton("nether_star", "Visitar la obra ganadora", "&7Parcela " + n, ANCHO, orden("/concurso visitar " + n))));
		if (!botones.isEmpty()) {
			botones.set(0, principal(botones.getFirst()));
		}
		botones.add(discreto(boton("Volver", null, ANCHO, orden("/concurso"))));
		Ventanas.abrir(
			j, "&6&l" + ULTIMO, true, DialogAction.CLOSE,
			List.of(texto("&fTema: &6" + Concurso.temaUltimo() + "&f."), Ventanas.podio(j, "Votos", l.stream().map(x -> Map.entry(x.quien, x.votos)).toList())), List.of(), botones, boton("Cerrar", null, 100, null), 1
		);
	}
}
