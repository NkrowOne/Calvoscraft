package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Vida;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * La Calvomática: una cabeza calva gigante con la calva de cristal, llena de cápsulas. Se paga con monedas del juego,
 * que solo se ganan jugando. El premio se sortea al pagar; lo demás es espectáculo, y si el jugador se va a mitad se le da igual.
 */
public final class Calvomatica {
	public static final String ETIQUETA = "calvoscraft_calvomatica";
	public static final int PRECIO = 100;
	/** A las tantas tiradas sin premio dorado, la siguiente lo es seguro. */
	public static final int SEGURO = 40;

	// Momentos de la tirada, en ticks.
	private static final int CAE = 40;
	private static final int TIEMBLA = 56;
	private static final int ABRE = 90;
	private static final int FIN = 170;

	/** Boca de la máquina, por donde sale la cápsula. La máquina mira al este. */
	private static final double X = coordenada("x");
	private static final double Y = coordenada("y");
	private static final double Z = coordenada("z");

	private static Tirada actual;

	private static final class Tirada {
		final ServerPlayer jugador;
		final Premios.Premio premio;
		final List<Display> adornos = new ArrayList<>();
		/** Las dos mitades de la cápsula: abajo blanca y arriba del color de la rareza. */
		Display.BlockDisplay[] capsula;
		int t;
		boolean dado;

		Tirada(ServerPlayer jugador, Premios.Premio premio) {
			this.jugador = jugador;
			this.premio = premio;
		}
	}

	private Calvomatica() {
	}

	/** Si el bloque es parte de la cabeza. La boca queda en X, delante, y el resto va hacia atrás. */
	static boolean es(BlockPos p) {
		return p.getX() <= X + 1 && p.getX() >= X - 10 && Math.abs(p.getZ() + 0.5 - Z) <= 5 && p.getY() >= Y - 2.3 && p.getY() < Y + 14;
	}

	private static double coordenada(String eje) {
		JsonObject o = Boceto.DATOS.getAsJsonObject("calvomatica");
		return o.get(eje).getAsDouble();
	}

	public static void tirar(ServerPlayer j) {
		if (!Proteccion.ciudad(j)) {
			j.sendSystemMessage(Texto.aviso("&cLa Calvomática está en la plaza: &e/ciudad"));
			return;
		}
		if (actual != null) {
			j.sendSystemMessage(Texto.de("&eEstá " + actual.jugador.getGameProfile().name() + " tirando. Espera un poquito"), true);
			return;
		}
		UUID id = j.getUUID();
		if (Parcelas.cuenta(id).fichas > 0) {
			Parcelas.cambiar(id, c -> c.fichas--);
		} else if (!Parcelas.pagar(id, PRECIO)) {
			j.sendSystemMessage(Texto.aviso("&cTe faltan &e" + (PRECIO - Parcelas.cuenta(id).monedas) + " monedas&c. Ivy te da más cada día."));
			return;
		}
		Premios.Premio p = Premios.sacar(j.getRandom(), Parcelas.cuenta(id).sinOro + 1 >= SEGURO);
		Parcelas.cambiar(id, c -> c.sinOro = p.rareza() == Premios.Rareza.CALVA ? 0 : c.sinOro + 1);
		actual = new Tirada(j, p);
		// Todos la ven desde el mismo sitio: la cabeza entera y la lengua, por donde sale la cápsula.
		j.teleportTo((ServerLevel) j.level(), X + 8, Y - 2.3, Z + 5, Set.of(), 113, -20, true);
	}

	private static void dar(Tirada t) {
		if (t.dado) {
			return;
		}
		t.dado = true;
		UUID id = t.jugador.getUUID();
		Premios.Premio p = t.premio;
		String resto = "";
		if (p.aura() != null) {
			if (Parcelas.cuenta(id).auras.contains(p.aura().clave())) {
				Parcelas.cambiar(id, c -> c.monedas += p.rareza().repetido);
				resto = " &7(repetida: +" + p.rareza().repetido + " monedas)";
			} else {
				Parcelas.cambiar(id, c -> {
					c.auras.add(p.aura().clave());
					c.aura = p.aura().clave();
				});
			}
		} else if (p.monedas() > 0) {
			Parcelas.cambiar(id, c -> c.monedas += p.monedas());
		} else {
			t.jugador.getInventory().placeItemBackInInventory(p.icono().get(), Prediction.SERVER_ONLY);
		}
		t.jugador.sendSystemMessage(Texto.aviso("&fTe ha tocado " + p.rareza().color + "&l" + p.nombre() + resto));
		if (p.rareza() == Premios.Rareza.CALVA) {
			t.jugador.level().getServer().getPlayerList().broadcastSystemMessage(
				Texto.aviso("&6✦ &f" + t.jugador.getGameProfile().name() + " ha sacado &6&l" + p.nombre() + " &fen la Calvomática"), false
			);
			Discord.ivy("✨ **" + t.jugador.getGameProfile().name() + "** ha sacado **" + p.nombre() + "** en la Calvomática");
		}
	}

	/** Al irse el jugador o apagarse el servidor: el premio no se pierde. */
	public static void cerrar(UUID quien) {
		if (actual != null && (quien == null || actual.jugador.getUUID().equals(quien))) {
			dar(actual);
			recoger(actual);
			actual = null;
		}
	}

	private static void recoger(Tirada t) {
		t.adornos.forEach(Display::discard);
		if (t.capsula != null) {
			for (Display mitad : t.capsula) {
				mitad.discard();
			}
			t.capsula = null;
		}
	}

	private static void sonar(ServerLevel nivel, SoundEvent s, float volumen, float tono) {
		nivel.playSound(null, X, Y, Z, s, SoundSource.BLOCKS, volumen, tono);
	}

	/** Mueve la cápsula entera: cada mitad gira alrededor del centro común. */
	private static void capsula(Tirada t, int ticks, float lado, float giro, float x, float y) {
		Quaternionf q = new Quaternionf().rotateZ(giro * 0.25F).rotateY(giro);
		for (int i = 0; i < 2; i++) {
			float encoge = i == 0 ? 1 : 0.94F;
			Vector3f tamano = new Vector3f(lado * encoge, lado / 2, lado * encoge);
			Vector3f esquina = new Vector3f(-tamano.x / 2, i == 0 ? -tamano.y : 0, -tamano.z / 2);
			mover(t.capsula[i], ticks, new Transformation(q.transform(esquina).add(x, y, 0), new Quaternionf(q), tamano, null));
		}
	}

	private static void mover(Display d, int ticks, Transformation t) {
		d.setTransformationInterpolationDuration(ticks);
		d.setTransformationInterpolationDelay(0);
		d.setTransformation(t);
	}

	private static <T extends Display> T poner(ServerLevel nivel, T d, double x, double y, double z) {
		d.setPos(x, y, z);
		d.setBrightnessOverride(new Brightness(15, 15));
		Vida.pasajera(nivel, d);
		return d;
	}

	/** Color de la cápsula de cada rareza. */
	private static final String[] COLORES = {"minecraft:light_gray_concrete", "minecraft:light_blue_concrete", "minecraft:magenta_concrete", "minecraft:gold_block"};
	private static final String[] CAPSULAS = {"light_blue", "yellow", "red", "lime", "orange", "white"};

	public static void tick(MinecraftServer servidor) {
		auras(servidor);
		Tirada t = actual;
		if (t == null) {
			return;
		}
		ServerLevel nivel = servidor.overworld();
		Premios.Rareza r = t.premio.rareza();
		int n = t.t++;
		if (n == 0) {
			for (int i = 0; i < CAPSULAS.length; i++) {
				Display.BlockDisplay d = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, nivel);
				d.setBlockState(Boceto.bloque("minecraft:" + CAPSULAS[i] + "_concrete"));
				t.adornos.add(poner(nivel, d, X - 4, Y + 10.6, Z));
			}
		}
		if (n < CAE && n % 4 == 0) {
			// Las cápsulas dan vueltas dentro de la calva.
			for (int i = 0; i < t.adornos.size(); i++) {
				double a = n * 0.28 + i * Math.TAU / t.adornos.size();
				Quaternionf q = new Quaternionf().rotateXYZ(n * 0.2F, n * 0.3F, i);
				mover(t.adornos.get(i), 4, new Transformation(
					new Vector3f((float) (2.2 * Math.cos(a)), (float) (Math.sin(n * 0.35 + i * 1.7) * 0.9), (float) (2.2 * Math.sin(a))), q, new Vector3f(0.75F), null
				));
			}
			sonar(nivel, SoundEvents.NOTE_BLOCK_HAT.value(), 0.7F, 0.8F + n * 0.02F);
		}
		if (n == CAE) {
			t.adornos.forEach(Display::discard);
			t.adornos.clear();
			t.capsula = new Display.BlockDisplay[2];
			for (int i = 0; i < 2; i++) {
				t.capsula[i] = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, nivel);
				t.capsula[i].setBlockState(Boceto.bloque(i == 0 ? "minecraft:white_concrete" : COLORES[0]));
			}
			capsula(t, 0, 0.5F, 0, -0.6F, 0);
			for (Display mitad : t.capsula) {
				poner(nivel, mitad, X, Y, Z);
			}
			sonar(nivel, SoundEvents.NOTE_BLOCK_BELL.value(), 1, 0.7F);
		}
		if (n == CAE + 2) {
			capsula(t, 12, 1.3F, 6.28F, 2.8F, 0.5F);
		}
		if (n >= TIEMBLA && n < ABRE) {
			// Va subiendo de color hasta donde llegue el premio.
			int nivelColor = Math.min((n - TIEMBLA) / 9, r.ordinal());
			if (n > TIEMBLA && (n - TIEMBLA) % 9 == 0 && (n - TIEMBLA) / 9 <= r.ordinal()) {
				t.capsula[1].setBlockState(Boceto.bloque(COLORES[nivelColor]));
				nivel.sendParticles(new DustParticleOptions(Premios.Rareza.values()[nivelColor].tinte, 1.2F), X + 2.8, Y + 0.6, Z, 25, 0.8, 0.8, 0.8, 0);
				sonar(nivel, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 0.7F + nivelColor * 0.3F);
			}
			if (n % 3 == 0) {
				float fuerza = 0.06F + (n - TIEMBLA) * 0.008F;
				capsula(t, 3, 1.3F + fuerza * 0.6F, 6.28F + (n % 6 == 0 ? fuerza : -fuerza) * 2, 2.8F, 0.5F);
				sonar(nivel, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5F, 0.6F + (n - TIEMBLA) * 0.035F);
			}
		}
		if (n == ABRE) {
			recoger(t);
			t.adornos.clear();
			Display.ItemDisplay premio = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, nivel);
			premio.setItemStack(t.premio.icono().get());
			premio.setItemTransform(ItemDisplayContext.FIXED);
			premio.setTransformation(new Transformation(null, null, new Vector3f(0.3F), null));
			t.adornos.add(poner(nivel, premio, X + 2.8, Y + 0.6, Z));
			Display.TextDisplay letrero = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
			letrero.setText(Texto.de(r.color + "&l" + r.nombre + "\n&f" + t.premio.nombre()));
			letrero.setBackgroundColor(0x90101820);
			letrero.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
			letrero.setTransformation(new Transformation(null, null, new Vector3f(1.2F), null));
			t.adornos.add(poner(nivel, letrero, X + 2.8, Y + 2.9, Z));
			nivel.sendParticles(new DustParticleOptions(r.tinte, 1.2F), X + 2.8, Y + 0.8, Z, 20 + 20 * r.ordinal(), 1.3, 1.1, 1.3, 0);
			sonar(nivel, r.ordinal() >= 2 ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, 1, r.ordinal() == 0 ? 1.4F : 1.1F);
			if (r == Premios.Rareza.CALVA) {
				nivel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, X + 2.8, Y + 1.5, Z, 160, 1.2, 1.4, 1.2, 0.5);
			}
			dar(t);
		}
		if (n > ABRE && n < FIN && (n - ABRE) % 10 == 2) {
			mover(t.adornos.getFirst(), 10, new Transformation(new Vector3f(0, 0.4F, 0), new Quaternionf().rotateY((n - ABRE) * 0.12F), new Vector3f(1.6F), null));
		}
		if (n >= FIN) {
			recoger(t);
			actual = null;
		}
	}

	private static void auras(MinecraftServer servidor) {
		if (servidor.getTickCount() % 5 != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			String clave = Parcelas.cuenta(j.getUUID()).aura;
			Premios.Aura a = clave == null ? null : Premios.aura(clave);
			// En combate o a escondidas no se ve: delataría al jugador.
			if (a != null && !j.isInvisible() && !j.isSpectator() && !j.isShiftKeyDown() && !Combate.enCombate(j) && Sesion.iniciada(j)) {
				((ServerLevel) j.level()).sendParticles(a.particula(), j.getX(), j.getY() + 2.1, j.getZ(), 1, 0.3, 0.12, 0.3, 0);
			}
		}
	}

	static Map<Premios.Rareza, String> tabla() {
		Map<Premios.Rareza, String> m = new java.util.EnumMap<>(Premios.Rareza.class);
		for (Premios.Rareza r : Premios.Rareza.values()) {
			m.put(r, r.color + r.nombre + " &7" + r.peso + " %");
		}
		return m;
	}
}
