package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Lo que piden los vecinos cuando su historia ya ha terminado: dos recados al día, de dos vecinos distintos. Cada jugador tiene los suyos. */
final class Recados {
	static final String TITULO = "Recados de hoy";
	static final int PAGA = 40;
	private static final int AL_DIA = 2;
	/** Hasta dónde llega la voz de un vecino. */
	private static final double A_MANO = 7;

	/** @param cosa cómo se dice en una frase, con su cantidad */
	record Recado(Item item, int n, String cosa, String dice) {
	}

	private static final List<Recado> LISTA = List.of(
		new Recado(Items.BREAD, 12, "12 panes", "Vienen visitas y en casa solo queda medio limón. ¿Me traes pan?"),
		new Recado(Items.APPLE, 10, "10 manzanas", "El médico me ha mandado comer fruta. Una al día, dice. Me las quiero quitar de encima hoy."),
		new Recado(Items.STRING, 12, "12 hilos", "Se me ha descosido el pantalón por donde más se nota. Necesito hilo y discreción."),
		new Recado(Items.TORCH, 32, "32 antorchas", "Anoche me levanté a oscuras y le di los buenos días a una escoba. Tráeme antorchas."),
		new Recado(Items.LEATHER, 8, "8 cueros", "Quiero hacerme un sofá. Por ahora tengo el sitio y las ganas de sentarme."),
		new Recado(Items.SUGAR_CANE, 16, "16 cañas de azúcar", "Voy a escribir mis memorias y no tengo papel. Con unas cañas me apaño."),
		new Recado(Items.COD, 8, "8 bacalaos", "He prometido una paella y he comprado el arroz. Solo el arroz. ¿Me consigues pescado?"),
		new Recado(Items.OAK_PLANKS, 48, "48 tablones de roble", "La puerta de mi casa se atranca, chirría y ayer se me cayó encima. Necesito madera."),
		new Recado(Items.EGG, 8, "8 huevos", "Me apetece una tortilla y la gallina no colabora. Tráeme tú los huevos."),
		new Recado(Items.CLAY_BALL, 24, "24 bolas de arcilla", "Me he apuntado a un taller de cerámica. Mi primer botijo tiene dos fondos y ningún agujero."),
		new Recado(Items.BONE, 16, "16 huesos", "Los geranios están tristes. Dicen que el polvo de hueso les sube el ánimo."),
		new Recado(Items.CARROT, 20, "20 zanahorias", "Me han dicho que son buenas para la vista. A ver si así encuentro las gafas."),
		new Recado(Items.COPPER_INGOT, 12, "12 lingotes de cobre", "El grifo gotea al compás y ya me sé la canción. Hay que cambiar la tubería."),
		new Recado(Items.PUMPKIN, 6, "6 calabazas", "Quiero asustar a los niños del barrio. Yo solo, de momento, les doy pena."),
		new Recado(Items.HONEY_BOTTLE, 4, "4 frascos de miel", "Llevo una semana con la garganta fatal. Con miel se me pasa y vuelvo a cantar en la ducha."),
		new Recado(Items.WOOL.pick(DyeColor.WHITE), 12, "12 bloques de lana blanca", "El colchón y yo ya no nos entendemos. Con lana nueva quizá lo arreglemos.")
	);

	private Recados() {
	}

	/** Quiénes le piden algo hoy. */
	static List<String> quienes(UUID id) {
		List<String> l = new ArrayList<>(Misiones.vecinos().stream().filter(v -> Misiones.terminada(id, v) && !Vecinos.atiende(v)).toList());
		// Quien termina hoy una historia no cambia los recados que ya tenía: se ordenan por un número propio de cada uno.
		l.sort(Comparator.comparingLong(v -> new Random(Economia.hoy() * 7919L ^ id.hashCode() * 31L ^ v.hashCode()).nextLong()));
		List<String> hechos = hechos(id);
		List<String> salen = new ArrayList<>(hechos);
		l.stream().filter(v -> !hechos.contains(v)).limit(Math.max(0, AL_DIA - hechos.size())).forEach(salen::add);
		return salen;
	}

	private static List<String> hechos(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.diaRecados == Economia.hoy() ? c.recados : List.of();
	}

	/** Los que le quedan por hacer. */
	static List<String> pendientes(UUID id) {
		List<String> hechos = hechos(id);
		return quienes(id).stream().filter(v -> !hechos.contains(v)).toList();
	}

	static Recado de(String vecino) {
		List<Recado> l = new ArrayList<>(LISTA);
		Collections.shuffle(l, new Random(Economia.hoy() * 104729L));
		// Los dos del mismo día son de vecinos distintos y piden cosas distintas.
		return l.get(Math.floorMod(Misiones.vecinos().indexOf(vecino), l.size()));
	}

	/** Al hacer clic en un vecino sin nada más que tratar con él. @return si ha abierto su recado */
	static boolean hablar(ServerPlayer j, String vecino) {
		if (!pendientes(j.getUUID()).contains(vecino)) {
			return false;
		}
		abrir(j, vecino, null);
		return true;
	}

	private static boolean cerca(ServerPlayer j, String vecino) {
		Vec3 p = Vecinos.donde(vecino);
		return p != null && Proteccion.ciudad(j) && p.distanceToSqr(j.position()) < A_MANO * A_MANO;
	}

	private static void abrir(ServerPlayer j, String vecino, String aviso) {
		Recado r = de(vecino);
		int lleva = SeCompra.tiene(j, r.item);
		List<DialogBody> cuerpo = new ArrayList<>();
		if (aviso != null) {
			cuerpo.add(Ventanas.texto(aviso));
		}
		cuerpo.add(Ventanas.texto("&f«" + r.dice + "»"));
		cuerpo.add(Ventanas.barra(Math.min(lleva, r.n), r.n, "&fTe pide &e" + r.cosa + "&f. Tienes " + lleva + "."));
		List<ActionButton> l = List.of(
			lleva >= r.n ? Ventanas.principal(Ventanas.boton("chest", "&fEntregar por ¤" + PAGA, null, 220, Ventanas.orden("/misiones entregar " + vecino)))
				: Ventanas.boton("chest", "&7Entregar por ¤" + PAGA, "&7Te faltan " + (r.n - lleva), 220, null)
		);
		Ventanas.abrir(j, "&6&lRecado de " + Misiones.corto(vecino), true, DialogAction.CLOSE, cuerpo, List.of(), l, Ventanas.boton("Ahora no", null, 120, null), 1);
	}

	static void entregar(ServerPlayer j, String vecino) {
		UUID id = j.getUUID();
		if (Obra.impideVender(j) || !pendientes(id).contains(vecino)) {
			return;
		}
		if (!cerca(j, vecino)) {
			j.sendSystemMessage(Texto.aviso("&cAcércate a " + Misiones.corto(vecino) + " para entregar el recado."));
			return;
		}
		Recado r = de(vecino);
		if (SeCompra.tiene(j, r.item) < r.n) {
			abrir(j, vecino, null);
			return;
		}
		SeCompra.quitar(j, r.item, r.n);
		Parcelas.cambiar(id, c -> {
			if (c.diaRecados != Economia.hoy()) {
				c.recados.clear();
				c.diaRecados = Economia.hoy();
			}
			c.recados.add(vecino);
			c.hechos.merge("recados", 1, Integer::sum); // Para el rango de vecino: la lista de arriba se vacía cada día.
			c.monedas += PAGA;
			Parcelas.anotar("Recados", PAGA);
		});
		Semana.sumar(j, "misiones", 1);
		Mercado.asentar(j);
		Vec3 p = Vecinos.donde(vecino);
		j.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, p.x, p.y + 1.4, p.z, 16, 0.5, 0.6, 0.5, 0);
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.3F);
		int quedan = pendientes(id).size();
		j.sendSystemMessage(Texto.aviso("&fRecado entregado: &e+¤" + PAGA + "&f. " + (quedan == 0 ? "Mañana habrá otros." : "Te queda otro. ")).append(quedan == 0 ? Texto.de("") : Texto.boton("&e[Verlo]", "/misiones recados", "&7Quién lo pide y qué necesita")));
	}

	/** Los dos de hoy, y el camino hasta quien los pide. */
	static void lista(ServerPlayer j) {
		UUID id = j.getUUID();
		List<String> todos = quienes(id), hechos = hechos(id);
		List<ActionButton> l = new ArrayList<>();
		for (String v : todos) {
			boolean hecho = hechos.contains(v);
			Recado r = de(v);
			l.add(Ventanas.boton(hecho ? "lime_dye" : BuiltInRegistries.ITEM.getKey(r.item).getPath(), (hecho ? "&a" : "&f") + Vecinos.nombre(v), hecho ? "&7Entregado" : "&7Necesita " + r.cosa + "\n&eMostrar el camino", 220, hecho ? null : Ventanas.orden("/misiones camino " + v)));
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto(
			todos.isEmpty() ? "&fCuando completes la historia de un vecino que no atienda una tienda, podrá pedirte recados. Empieza en &e/misiones&f." : pendientes(id).isEmpty() ? "&fHas entregado los recados de hoy. Mañana habrá otros." : "&fCada recado se paga a &e¤" + PAGA + "&f. Mañana habrá otros.")),
			List.of(), l, Ventanas.boton("Volver", null, 120, Ventanas.orden("/misiones")), 1);
	}

	static void camino(ServerPlayer j, String vecino) {
		if (!pendientes(j.getUUID()).contains(vecino)) {
			return;
		}
		if (cerca(j, vecino)) {
			abrir(j, vecino, null);
			return;
		}
		String nombre = Misiones.corto(vecino);
		j.sendSystemMessage(Seguimiento.puesto(j, vecino, "&fHabla con &e" + nombre) ? Texto.aviso("&fSigue la flecha y habla con &e" + nombre + "&f.") : Texto.aviso("&fYa no se muestra el camino hasta &e" + nombre + "&f."));
	}
}
