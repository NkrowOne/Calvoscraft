package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Recompensas;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** El podio de la plaza, con la figura de quien ganó el último torneo. Los modelos los dibuja herramientas/generar_torneo.py. */
public final class Campeon {
	public static final String ETIQUETA = "calvoscraft_campeon";
	/** En línea con el banco de la plaza, pasada su jardinera, y mirando hacia quien llega: así deja libre el paso. */
	private static final double X = 12.5, Y = 75, Z = 9.5;
	/** Donde estaba al principio, en mitad del paso. */
	private static final BlockPos ANTES = new BlockPos(10, 75, 11);
	private static final float GIRO = 72, TAMANO = 1.15F;
	private static final double ALTO = 1;
	private static final int FONDO = 0xD01E1A2C;
	private static final Brightness TARDE = new Brightness(11, 15), PLENA = new Brightness(15, 15);
	private static final List<Vida.Pieza> PIEZAS = new ArrayList<>();

	private Campeon() {
	}

	/** Delante del podio. */
	public static Vec3 donde() {
		return new Vec3(X, Y, Z);
	}

	static void preparar(ServerLevel nivel) {
		PIEZAS.clear();
		Estatua.retirar(nivel, ANTES);
		colocar(nivel);
	}

	/** Cuando alguien gana un torneo. */
	public static void estrenar(ServerLevel nivel) {
		PIEZAS.forEach(Vida::quitar);
		PIEZAS.clear();
		colocar(nivel);
		nivel.sendParticles(ParticleTypes.FIREWORK, X, Y + 3, Z, 90, 0.5, 0.8, 0.5, 0.16);
		nivel.sendParticles(ParticleTypes.POOF, X, Y + 1.5, Z, 40, 0.6, 0.8, 0.6, 0.04);
		nivel.playSound(null, BlockPos.containing(X, Y, Z), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.BLOCKS, 1.5F, 1);
	}

	private static void colocar(ServerLevel nivel) {
		Recompensas.Primero quien = Recompensas.delTorneo();
		if (quien == null) {
			return;
		}
		Estatua.asentar(nivel, BlockPos.containing(X, Y, Z));
		PIEZAS.add(Vida.poner(X, Y + 0.5, Z, () -> {
			Adorno.Figura podio = new Adorno.Figura(nivel, "torneo/podio", Adorno::conGraficos);
			podio.setTransformation(Adorno.forma(0, 0, 0, new Quaternionf().rotateY((float) Math.toRadians(-GIRO)), 1));
			podio.setBrightnessOverride(TARDE);
			return podio;
		}));
		PIEZAS.add(Vida.poner(X, Y + 0.5, Z, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", FigurasBedrock.obra("torneo/podio")).con("giro", GIRO)));
		for (boolean graficos : new boolean[] {true, false}) {
			PIEZAS.add(Vida.poner(X, Y + ALTO, Z, () -> {
				Adorno.Muneco m = new Adorno.Muneco(nivel, null, ETIQUETA, quien.aspecto(), j -> Adorno.sencillo(j) != graficos);
				m.getAttribute(Attributes.SCALE).setBaseValue(TAMANO);
				m.setItemSlot(EquipmentSlot.HEAD, graficos ? modelo("obra/laurel") : new ItemStack(Items.GOLDEN_HELMET));
				if (graficos) {
					m.setItemSlot(EquipmentSlot.MAINHAND, modelo("torneo/copa"));
				}
				m.mirar(GIRO);
				return m;
			}));
		}
		PIEZAS.add(Vida.poner(X, Y, Z, () -> new Adorno.Zona(nivel, 1.6F, 1, ETIQUETA, j -> true)));
		PIEZAS.add(Vida.poner(X, Y + ALTO + 2.35 * TAMANO, Z, () -> {
			Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
			t.setText(Texto.de(" &6&lTorneo del viernes \n &f&l" + quien.nombre() + " "));
			t.setLineWidth(1000);
			t.setBackgroundColor(FONDO);
			t.setFlags(Display.TextDisplay.FLAG_SHADOW);
			t.setBrightnessOverride(PLENA);
			t.setTransformation(new Transformation(null, null, new Vector3f(0.9F), null));
			t.setViewRange(0.6F);
			t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
			return t;
		}));
	}

	private static ItemStack modelo(String cual) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual));
		return i;
	}
}
