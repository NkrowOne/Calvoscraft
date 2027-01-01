package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

/** El dueño deja su parcela como el primer día, sin perderla. Lo borra todo, así que se confirma dos veces: sin haber visto las dos ventanas, la orden no hace nada. */
public final class MenuRestaurar {
	/** Lo que vale cada confirmación, en ticks. */
	private static final int PLAZO = 20 * 120;

	/** La última ventana que se le ha enseñado: de qué parcela, cuál de las dos y hasta cuándo sirve. */
	private record Paso(int parcela, int cual, int hasta) {
	}

	private static final Map<UUID, Paso> PASOS = new HashMap<>();

	private MenuRestaurar() {
	}

	public static void salir(UUID id) {
		PASOS.remove(id);
	}

	private static String impide(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t == null || !t.dueno.equals(j.getUUID()) ? "&cEsa parcela no es tuya. "
			: t.porVaciar || Vaciado.enMarcha(p) ? "&eLa parcela " + p.id() + " ya se está vaciando. " : null;
	}

	/** @param paso 0, lo pide; 1, ha aceptado la primera ventana; 2, también la segunda */
	static void pedir(ServerPlayer j, Plano.Parcela p, int paso) {
		String impide = impide(j, p);
		if (impide != null) {
			PASOS.remove(j.getUUID());
			j.sendSystemMessage(Texto.aviso(impide).append(Texto.boton("&e[Ver mis parcelas]", "/parcela lista", "&7Abre la lista de tus parcelas")));
			return;
		}
		int ahora = CalvosCraft.servidor().getTickCount();
		Paso visto = PASOS.remove(j.getUUID());
		if (paso > 0 && (visto == null || visto.parcela != p.id() || visto.cual != paso || ahora > visto.hasta)) {
			paso = 0;
		}
		if (paso == 2) {
			restaurar(j, p);
			return;
		}
		PASOS.put(j.getUUID(), new Paso(p.id(), paso + 1, ahora + PLAZO));
		Juegos.sonar(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.8F, paso == 0 ? 0.8F : 0.6F);
		if (paso == 0) {
			primera(j, p);
		} else {
			segunda(j, p);
		}
	}

	private static void primera(ServerPlayer j, Plano.Parcela p) {
		String concurso = Concurso.autor(p) == null ? "" : "\n&eTu obra dejará de participar en el concurso de construcción.";
		abrir(
			j, "&c&l¿Seguro que quieres restaurar la parcela " + p.id() + "?",
			"&cSe eliminará todo su contenido: construcciones, sótano, cofres con su contenido, decoración y criaturas.",
			"&fNo se puede deshacer. Conservarás la parcela, los permisos para construir, tus monedas y tu baúl." + concurso,
			List.of(no(), Ventanas.boton("&cContinuar", "&7Falta otra confirmación", 150, Ventanas.orden("/parcela restaurar " + p.id() + " continuar")))
		);
	}

	/** Los botones van al revés que en la primera: un doble clic en «Continuar» cae en «No, conservarla». */
	private static void segunda(ServerPlayer j, Plano.Parcela p) {
		abrir(
			j, "&c&lÚltima confirmación",
			"&cVas a eliminar todo el contenido de tu parcela " + p.id() + ".",
			"&fNadie podrá recuperarlo después. ¿Quieres continuar?",
			List.of(Ventanas.boton("&cSí, restaurar la parcela", null, 150, Ventanas.orden("/parcela restaurar " + p.id() + " confirmar")), no())
		);
	}

	private static ActionButton no() {
		return Ventanas.boton("&fNo, conservarla", null, 150, null);
	}

	private static void abrir(ServerPlayer j, String titulo, String aviso, String detalle, List<ActionButton> botones) {
		// La señal es una letra muy alta: las líneas vacías le reservan el sitio. En Bedrock ya lo hace su propia letra.
		boolean tactil = Bedrock.es(j);
		DialogBody alerta = new PlainMessage(Marca.poner(Component.literal(tactil ? "" : "\n\n\n\n").append(Texto.alerta()).append(tactil ? "" : "\n"), "alerta"), 320);
		Ventanas.abrir(
			j, Marca.poner(Texto.de(titulo), "v=1;peligro"), true, DialogAction.CLOSE, List.of(alerta, Ventanas.texto(aviso), Ventanas.texto(detalle)), List.of(), botones, null, 2
		);
	}

	private static void restaurar(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (!t.creativa) {
			Mudanza.hacer(j, p); // Lo que guardaba de supervivencia se le da antes de borrarla.
		}
		Concurso.restaurada(p);
		t.porVaciar = true;
		Parcelas.guardar();
		for (ServerPlayer otro : CalvosCraft.servidor().getPlayerList().getPlayers()) {
			if (otro != j && otro.level() == Comandos.ciudad() && Plano.zona(otro.getBlockX(), otro.getBlockZ()) == p.id()) {
				otro.sendSystemMessage(Texto.aviso("&e" + j.getGameProfile().name() + " está restaurando esta parcela. &fTe hemos trasladado a la entrada."));
			}
		}
		Inmobiliaria.desalojar(p);
		Vaciado.encolar(p);
		CalvosCraft.LOG.info("{} restaura su parcela {}", j.getGameProfile().name(), p.id());
		j.sendSystemMessage(Texto.aviso("&eTu parcela " + p.id() + " se está restaurando. &fRecibirás un aviso cuando puedas construir."));
	}
}
