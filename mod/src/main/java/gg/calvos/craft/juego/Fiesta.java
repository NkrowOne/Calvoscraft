package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.texto;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.MusicaFiesta;
import gg.calvos.craft.ciudad.SalaFiestas;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que se puede hacer en el Party Club Sahur: la taquilla, el pase VIP, las bebidas, la votación de la música y los asientos. Las máquinas de baile están en {@link Baile} y las fotos, en {@link Fotomaton}.
 * Qué bloque hace cada cosa lo dice herramientas/ciudad/fiesta.py, «toca».
 */
public final class Fiesta {
	static final String CLAVE = "fiesta";
	static final int PASE = 2500, BEBIDA = 10;
	private static final double LEJOS = 7;
	private static final int CADA = 10, MINUTO = 1200;
	/** Entre un aviso del portero y el siguiente, para quien insiste. */
	private static final int INSISTE = 100;
	/** Por debajo de esta altura está La Pista. */
	private static final int PISTA = 73;

	/** @param cuanto la fuerza del efecto, desde cero */
	private enum Bebida {
		ATARDECER("Atardecer", "naranja, piña y granada", "caminas más rápido", MobEffects.SPEED, 0),
		MAREA("Marea Azul", "coco, lima y arándanos", "caes despacio", MobEffects.SLOW_FALLING, 0),
		MENTA("Menta Fresca", "menta, pepino y manzana", "saltas más alto", MobEffects.JUMP_BOOST, 1),
		RUBI("Rubí", "frutos rojos y jengibre", "tu silueta brilla", MobEffects.GLOWING, 0);

		private final String nombre, lleva, hace;
		private final Holder<MobEffect> efecto;
		private final int cuanto;

		Bebida(String nombre, String lleva, String hace, Holder<MobEffect> efecto, int cuanto) {
			this.nombre = nombre;
			this.lleva = lleva;
			this.hace = hace;
			this.efecto = efecto;
			this.cuanto = cuanto;
		}
	}

	private static final Map<BlockPos, String> TOCA = new HashMap<>();
	private static boolean leido;
	/** Lo último que ha tocado cada uno: sus botones solo valen si sigue al lado. */
	private static final Map<UUID, Map.Entry<BlockPos, String>> TOCADO = new HashMap<>();
	private static final Map<UUID, Bebida> BEBIDO = new HashMap<>();
	/** Quienes han pedido una copa y aún no se la han servido. */
	private static final Set<UUID> ESPERAN = new HashSet<>();
	private static final Map<UUID, Integer> AVISADO = new HashMap<>();

	private Fiesta() {
	}

	/** Qué hacer al tocar este bloque, o null si no es de la sala. */
	static Consumer<ServerPlayer> en(BlockPos p) {
		if (!leido) {
			leido = true;
			JsonObject datos = SalaFiestas.datos();
			if (datos != null) {
				for (JsonElement e : datos.getAsJsonArray("toca")) {
					JsonArray a = e.getAsJsonArray();
					TOCA.put(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()), a.get(3).getAsString());
				}
			}
		}
		String que = TOCA.get(p);
		return que == null ? null : j -> tocar(j, p.immutable(), que);
	}

	/** Al hacer clic en alguien de la sala: lo mismo que en su barra, su taquilla o su cabina. @param donde los pies de esa persona */
	static void hablar(ServerPlayer j, Vec3 donde) {
		en(BlockPos.ZERO);
		TOCA.entrySet().stream().filter(t -> !t.getValue().equals("asiento") && Math.abs(t.getKey().getY() - donde.y) < 1.6)
			.min(Comparator.comparingDouble(t -> t.getKey().distToCenterSqr(donde))).filter(t -> t.getKey().closerToCenterThan(donde, 4)).ifPresent(t -> tocar(j, t.getKey(), t.getValue()));
	}

	private static void tocar(ServerPlayer j, BlockPos p, String que) {
		if (j.isSpectator() || !j.isAlive() || ocupado(j)) {
			return;
		}
		TOCADO.put(j.getUUID(), Map.entry(p, que));
		switch (que) {
			case "asiento" -> sentar(j, p);
			case "taquilla" -> taquilla(j);
			case "portero" -> portero(j);
			case "barra", "barra_vip" -> barra(j);
			case "cabina" -> cabina(j);
			case "fotomaton" -> Fotomaton.empezar(j);
			default -> {
				if (que.startsWith(Reservado.CLAVE)) {
					Reservado.tocar(j);
				} else {
					Baile.tocar(j, que.charAt(que.length() - 1) - '0');
				}
			}
		}
	}

	/** Si sus teclas de moverse sirven ahora para otra cosa: está en una máquina de baile o en la cabina. */
	static boolean ocupado(ServerPlayer j) {
		return Baile.juega(j) || Cabina.pincha(j);
	}

	/** Lo que tiene al lado y ha tocado, o "". */
	static String junto(ServerPlayer j) {
		Map.Entry<BlockPos, String> t = TOCADO.get(j.getUUID());
		return t != null && j.level() == CalvosCraft.servidor().overworld() && t.getKey().closerToCenterThan(j.position(), LEJOS) ? t.getValue() : "";
	}

	static void encima(ServerPlayer j, String texto) {
		encima(j, Texto.de(texto));
	}

	static void encima(ServerPlayer j, Component texto) {
		j.sendSystemMessage(texto, true);
	}

	/** En grande, durante esos tics. */
	static void grande(ServerPlayer j, String titulo, String debajo, int dura) {
		grande(j, titulo, Texto.de(debajo), dura);
	}

	static void grande(ServerPlayer j, String titulo, Component debajo, int dura) {
		j.connection.send(new ClientboundSetTitlesAnimationPacket(0, dura, 4));
		j.connection.send(new ClientboundSetSubtitleTextPacket(debajo));
		j.connection.send(new ClientboundSetTitleTextPacket(Texto.de(titulo)));
	}

	static void suena(ServerPlayer j, SoundEvent que, float fuerza, float tono) {
		j.level().playSound(null, j.getX(), j.getY() + 1, j.getZ(), que, SoundSource.PLAYERS, fuerza, tono);
	}

	// --- Llegar ----------------------------------------------------------------------------------------------------

	/** /fiesta: dentro, lo que hay en cada planta; desde fuera, el camino. */
	static void ir(ServerPlayer j) {
		if (SalaFiestas.datos() == null) {
			return;
		}
		if (SalaFiestas.dentro(j)) {
			taquilla(j);
			return;
		}
		if (CLAVE.equals(Seguimiento.lugar(j))) {
			Seguimiento.dejar(j);
			j.sendSystemMessage(Descubre.camino(CLAVE, false));
			return;
		}
		Seguimiento.lugar(j, CLAVE);
		j.sendSystemMessage(Descubre.camino(CLAVE, true));
	}

	/** Delante de la taquilla, para la flecha. */
	static Vec3 donde() {
		JsonObject datos = SalaFiestas.datos();
		if (datos == null) {
			return null;
		}
		JsonObject t = datos.getAsJsonObject("taquilla");
		return new Vec3(t.get("x").getAsDouble(), t.get("y").getAsDouble(), t.get("z").getAsDouble());
	}

	// --- La taquilla y el pase VIP ---------------------------------------------------------------------------------

	static boolean vip(ServerPlayer j) {
		return Parcelas.cuenta(j.getUUID()).vip;
	}

	private static List<MutableComponent> planta(String cual, String que) {
		return List.of(Texto.de("&f" + cual), Texto.de("&e" + que));
	}

	private static List<ActionButton> comprar(ServerPlayer j) {
		return vip(j) ? List.of() : List.of(Ventanas.principal(boton("gold_ingot", "&e&lComprar el pase por ¤" + PASE, "&7Tienes ¤" + Texto.numero(Parcelas.cuenta(j.getUUID()).monedas), 244, orden("/fiesta pase"))));
	}

	private static void taquilla(ServerPlayer j) {
		List<DialogBody> cuerpo = List.of(
			Ventanas.tabla("Planta:150,Qué hay", List.of(
				planta("Sótano", "La Pista, con cabina y barra: copas a ¤" + BEBIDA), planta("Primera", "Coctelería: copas a ¤" + BEBIDA), planta("Segunda", "Máquinas de baile y fotomatón"), planta("Tercera", "Sala VIP, con reservados"), planta("Azotea", "Piscina y terraza, con el pase VIP")
			)),
			texto(vip(j) ? "&aTienes el pase VIP&f. En la sala VIP las bebidas son gratis y puedes pedir botellas con bengalas. En la cabina de La Pista puedes pinchar."
				: "&fEl pase VIP vale para siempre: sala propia con bebidas gratis, piscina en la azotea, botellas con bengalas en los reservados y turnos para pinchar en La Pista.")
		);
		Ventanas.abrir(j, "&6&lParty Club Sahur", true, DialogAction.CLOSE, cuerpo, List.of(), comprar(j), Ventanas.abajo(boton("Cerrar", null, 120, null)), 1);
	}

	private static void portero(ServerPlayer j) {
		if (vip(j)) {
			encima(j, "&aTienes el pase VIP. &fSube por la escalera");
			return;
		}
		Ventanas.abrir(
			j, "&6&lSala VIP", true, DialogAction.CLOSE,
			List.of(texto("&fPara subir necesitas el &epase VIP&f. Lo compras una vez y vale para siempre."), texto("&fIncluye las bebidas gratis, la piscina de la azotea, botellas con bengalas en los reservados y turnos para pinchar en La Pista.")),
			List.of(), comprar(j), Ventanas.abajo(boton("Ahora no", null, 120, null)), 1
		);
	}

	static void pase(ServerPlayer j) {
		String junto = junto(j);
		if (!junto.equals("taquilla") && !junto.equals("portero")) {
			j.sendSystemMessage(Texto.aviso("&eEl pase VIP se compra en la taquilla del Party Club Sahur."));
			return;
		}
		if (vip(j)) {
			encima(j, "&aYa tienes el pase VIP");
			return;
		}
		if (!cobrar(j, PASE, "Pase VIP")) {
			return;
		}
		Parcelas.cambiar(j.getUUID(), c -> c.vip = true);
		Compras.sonar(j, true);
		j.sendSystemMessage(Texto.aviso("&a¡Ya tienes el pase VIP! &fLa sala VIP está en la tercera planta, y la piscina, en la azotea."));
	}

	static boolean cobrar(ServerPlayer j, int precio, String motivo) {
		if (Parcelas.pagar(j.getUUID(), precio, motivo)) {
			return true;
		}
		Compras.decirFaltan(j, precio);
		return false;
	}

	private static void vigilar(ServerPlayer j, int t) {
		if (!SalaFiestas.enVip(j) || vip(j) || Contrarreloj.corre(j) || Proteccion.libre(j) || j.isSpectator() || !Sesion.iniciada(j)) {
			return;
		}
		SalaFiestas.sacar(j);
		if (t - AVISADO.getOrDefault(j.getUUID(), -INSISTE) >= INSISTE) {
			AVISADO.put(j.getUUID(), t);
			j.sendSystemMessage(Texto.aviso("&eLa sala VIP es para quien tiene el pase. &fHabla con el portero para comprarlo."));
		}
	}

	// --- Las bebidas -----------------------------------------------------------------------------------------------

	private static void barra(ServerPlayer j) {
		boolean gratis = junto(j).equals("barra_vip"), pista = TOCADO.get(j.getUUID()).getKey().getY() < PISTA;
		List<ActionButton> botones = new ArrayList<>();
		for (Bebida b : Bebida.values()) {
			botones.add(boton("calvoscraft:fiesta/copa_" + b.name().toLowerCase(), "&f" + b.nombre + (gratis ? "" : " · &e¤" + BEBIDA), "&7Lleva " + b.lleva + "\nCon ella, " + b.hace, 160, orden("/fiesta bebida " + (b.ordinal() + 1))));
		}
		Ventanas.abrir(
			j, gratis ? "&6&lBarra VIP" : pista ? "&6&lBarra de La Pista" : "&6&lCoctelería", true, DialogAction.CLOSE,
			List.of(texto("&fCombinados de la casa" + (gratis ? ", gratis con tu pase. " : " a &e¤" + BEBIDA + "&f. ") + "Su efecto dura un minuto, mientras estés en el Party Club Sahur. Si bebes varios seguidos, te mareas."), Ventanas.saldo(j)),
			List.of(), botones, Ventanas.abajo(boton("Cerrar", null, 120, null)), 2
		);
	}

	/** Se la piden a quien atiende la barra, que la prepara y se la deja delante. Se paga al servirla. */
	static void beber(ServerPlayer j, int cual) {
		String junto = junto(j);
		if (!junto.startsWith("barra") || cual < 1 || cual > Bebida.values().length) {
			j.sendSystemMessage(Texto.aviso("&eAcércate a una barra del Party Club Sahur y habla con quien la atiende."));
			return;
		}
		if (ESPERAN.contains(j.getUUID())) {
			encima(j, "&fYa te están preparando una copa");
			return;
		}
		boolean gratis = junto.equals("barra_vip");
		if (!gratis && Parcelas.cuenta(j.getUUID()).monedas < BEBIDA) {
			Compras.decirFaltan(j, BEBIDA);
			return;
		}
		Bebida b = Bebida.values()[cual - 1];
		if (SalaFiestas.servir(j, "vaso_" + b.name().toLowerCase(), () -> tomar(j, b, gratis), () -> ESPERAN.remove(j.getUUID()))) {
			ESPERAN.add(j.getUUID());
			encima(j, "&e" + b.nombre + " &f· ¡Marchando!");
		} else {
			tomar(j, b, gratis);
		}
	}

	private static void tomar(ServerPlayer j, Bebida b, boolean gratis) {
		ESPERAN.remove(j.getUUID());
		if (j.hasDisconnected() || !j.isAlive() || !SalaFiestas.dentro(j) || !gratis && !cobrar(j, BEBIDA, "Coctelería")) {
			return;
		}
		pasar(j);
		BEBIDO.put(j.getUUID(), b);
		j.addEffect(new MobEffectInstance(b.efecto, MINUTO, b.cuanto, false, false, true));
		j.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
		suena(j, SoundEvents.GENERIC_DRINK.value(), 0.7F, 1);
		((ServerLevel) j.level()).sendParticles(ParticleTypes.WAX_ON, j.getX(), j.getY() + 2.2, j.getZ(), 8, 0.3, 0.1, 0.3, 0.1);
		encima(j, "&e" + b.nombre + " &f· Durante un minuto, " + b.hace);
		Mareo.beber(j, SalaFiestas::dentro);
	}

	/** Se le pasa el efecto de la última. */
	private static void pasar(ServerPlayer j) {
		Bebida b = BEBIDO.remove(j.getUUID());
		if (b != null) {
			j.removeEffect(b.efecto);
		}
	}

	// --- La música -------------------------------------------------------------------------------------------------

	private static void cabina(ServerPlayer j) {
		List<String> temas = MusicaFiesta.temas();
		if (temas.isEmpty()) {
			return;
		}
		String pincha = Cabina.ahora();
		int[] votos = MusicaFiesta.votos();
		int mio = MusicaFiesta.voto(j.getUUID()), faltan = MusicaFiesta.faltan(CalvosCraft.servidor());
		List<ActionButton> botones = new ArrayList<>();
		for (int i = 0; i < temas.size(); i++) {
			botones.add(boton("calvoscraft:fiesta/cartel_vinilo", (i == mio ? "&a" : "&f") + temas.get(i) + (votos[i] == 0 ? "" : " · &e" + votos[i] + (votos[i] == 1 ? " voto" : " votos")), i == mio ? "&7Es tu voto" : "&7Votar por este tema", 160, orden("/fiesta votar " + (i + 1))));
		}
		if (vip(j) && pincha == null) {
			botones.add(Ventanas.principal(boton("calvoscraft:fiesta/bola", "&a&lPinchar en La Pista", "&7Un minuto y medio de humo, confeti y bocina", 244, orden("/fiesta pinchar"))));
		}
		List<DialogBody> cuerpo = new ArrayList<>(List.of(texto("&fSuena &e" + temas.get(MusicaFiesta.suena()) + "&f. El siguiente tema empieza en " + (faltan < 60 ? faltan + " s" : faltan / 60 + " min y " + faltan % 60 + " s") + ". ¿Cuál quieres escuchar?")));
		if (pincha != null || !vip(j)) {
			cuerpo.add(texto(pincha != null ? pincha : "&fCon el &epase VIP &ftambién puedes pinchar desde aquí."));
		}
		Ventanas.abrir(
			j, "&6&lCabina", true, DialogAction.CLOSE, cuerpo, List.of(), botones, Ventanas.abajo(boton("Cerrar", null, 120, null)), 2
		);
	}

	static void votar(ServerPlayer j, int cual) {
		List<String> temas = MusicaFiesta.temas();
		if (!junto(j).equals("cabina") || cual < 1 || cual > temas.size()) {
			j.sendSystemMessage(Texto.aviso("&eAcércate a la cabina de La Pista y haz clic en ella."));
			return;
		}
		MusicaFiesta.votar(j.getUUID(), cual - 1);
		suena(j, SoundEvents.UI_LOOM_SELECT_PATTERN, 0.7F, 1.2F);
		encima(j, "&fHas votado por &e" + temas.get(cual - 1));
	}

	private static void sentar(ServerPlayer j, BlockPos p) {
		if (SalaFiestas.sentar(j, p)) {
			encima(j, Bedrock.es(j) ? "&eAgáchate &fpara levantarte" : "&fPulsa &eShift &fpara levantarte");
		} else {
			encima(j, "&eEse asiento está ocupado");
		}
	}

	// --- Cada tic --------------------------------------------------------------------------------------------------

	public static void tick(MinecraftServer s) {
		if (SalaFiestas.datos() == null) {
			return;
		}
		int t = s.getTickCount();
		Baile.tick();
		Cabina.tick(t);
		Reservado.tick(t);
		Fotomaton.tick();
		if (t % CADA == 0) {
			for (ServerPlayer j : s.overworld().players()) {
				vigilar(j, t);
			}
			for (UUID id : List.copyOf(BEBIDO.keySet())) {
				ServerPlayer j = s.getPlayerList().getPlayer(id);
				if (j == null) {
					BEBIDO.remove(id);
				} else if (!SalaFiestas.dentro(j)) {
					pasar(j);
				}
			}
		}
	}

	public static void salir(ServerPlayer j) {
		Baile.salir(j);
		Cabina.salir(j);
		Reservado.salir(j);
		SalaFiestas.levantar(j);
		pasar(j);
		Mareo.quitar(j);
		Fotomaton.salir(j);
		TOCADO.remove(j.getUUID());
		ESPERAN.remove(j.getUUID());
		AVISADO.remove(j.getUUID());
	}

	/** Al apagar. */
	public static void cerrar() {
		Baile.cerrar();
		Reservado.cerrar();
		Mareo.cerrar();
		SalaFiestas.levantarTodos();
	}
}
