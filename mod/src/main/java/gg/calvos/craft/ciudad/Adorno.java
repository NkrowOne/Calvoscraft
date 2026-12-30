package gg.calvos.craft.ciudad;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.math.Transformation;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.storage.TagValueInput;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Piezas de los personajes de la ciudad: no se guardan con el mundo y cada una decide qué jugadores la ven. */
final class Adorno {
	/** De noche siguen viéndose, como bajo una farola. */
	private static final Brightness FAROLA = new Brightness(11, 15);
	private static final Brightness PLENA = new Brightness(15, 15);

	private Adorno() {
	}

	static boolean esBedrock(ServerPlayer j) {
		return Bedrock.es(j);
	}

	/** Si ve los modelos propios. Los demás de Java ven un muñeco normal, vestido con los mismos colores. */
	static boolean conGraficos(ServerPlayer j) {
		return !esBedrock(j) && PaqueteRecursos.tiene(j);
	}

	/** El de Java que juega sin ellos. Los de Bedrock tienen los suyos: ver {@link FigurasBedrock}. */
	static boolean sencillo(ServerPlayer j) {
		return !esBedrock(j) && !PaqueteRecursos.tiene(j);
	}

	/** Modelo del paquete del servidor. */
	static final class Figura extends Display.ItemDisplay {
		private final Predicate<ServerPlayer> ve;
		private Transformation forma;

		Figura(ServerLevel nivel, String modelo, Predicate<ServerPlayer> ve) {
			super(EntityTypes.ITEM_DISPLAY, nivel);
			this.ve = ve;
			this.modelo(modelo);
			this.setBrightnessOverride(FAROLA);
			this.setPosRotInterpolationDuration(7);
		}

		void modelo(String modelo) {
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, modelo));
			this.setItemStack(i);
		}

		/** Lleva la pieza a otra postura en esos tics; el movimiento lo dibuja el cliente. No gasta red si no cambia nada. */
		void mover(Transformation nueva, int tics) {
			if (nueva.equals(this.forma)) {
				return;
			}
			this.forma = nueva;
			this.setTransformationInterpolationDuration(tics);
			this.setTransformationInterpolationDelay(0);
			this.setTransformation(nueva);
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return this.ve.test(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	static final class Letrero extends Display.TextDisplay {
		private final Predicate<ServerPlayer> ve;

		Letrero(ServerLevel nivel, Component texto, int ancho, int fondo, Predicate<ServerPlayer> ve) {
			super(EntityTypes.TEXT_DISPLAY, nivel);
			this.ve = ve;
			this.setText(texto);
			this.setLineWidth(ancho);
			this.setBackgroundColor(fondo);
			this.setBillboardConstraints(BillboardConstraints.CENTER);
			this.setBrightnessOverride(PLENA);
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return this.ve.test(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** Zona invisible que recoge los clics. */
	static final class Zona extends Interaction {
		private final Predicate<ServerPlayer> ve;

		Zona(ServerLevel nivel, float ancho, float alto, String etiqueta, Predicate<ServerPlayer> ve) {
			super(EntityTypes.INTERACTION, nivel);
			this.ve = ve;
			this.setWidth(ancho);
			this.setHeight(alto);
			this.setResponse(true);
			this.addTag(etiqueta);
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return this.ve.test(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	static final class Muneco extends Mannequin {
		private final Predicate<ServerPlayer> ve;

		/** @param perfil aspecto, en el formato de {@code /summon mannequin} */
		Muneco(ServerLevel nivel, String nombre, String etiqueta, String perfil, Predicate<ServerPlayer> ve) {
			super(EntityTypes.MANNEQUIN, nivel);
			this.ve = ve;
			try {
				this.load(TagValueInput.create(ProblemReporter.DISCARDING, nivel.registryAccess(), TagParser.parseCompoundFully(
					"{immovable:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,hide_description:1b,Tags:[\"" + etiqueta + "\"],profile:" + perfil + "}"
				)));
			} catch (CommandSyntaxException e) {
				throw new IllegalStateException(perfil, e);
			}
			// Con los gráficos del servidor lleva el nombre en un Globo.
			if (nombre != null) {
				this.setCustomName(Component.literal(nombre));
			}
		}

		/** Ropa de cuero teñida: camisa, pantalón y, si hay tercer color, gorro. */
		Muneco vestir(int... colores) {
			Item[] prendas = {Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_HELMET};
			EquipmentSlot[] huecos = {EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.HEAD};
			for (int i = 0; i < colores.length; i++) {
				ItemStack prenda = new ItemStack(prendas[i]);
				prenda.set(DataComponents.DYED_COLOR, new DyedItemColor(colores[i]));
				this.setItemSlot(huecos[i], prenda);
			}
			return this;
		}

		/** El nombre normal del juego se ve desde muy lejos y a través de las paredes: solo se enciende si hay cerca alguien que lo necesite. */
		void nombrar() {
			double lejos = Globo.NOMBRE_SE_VE * Globo.NOMBRE_SE_VE;
			this.setCustomNameVisible(this.level().players().stream().anyMatch(j -> j instanceof ServerPlayer s && this.ve.test(s) && this.distanceToSqr(j) < lejos));
		}

		void mirar(float giro) {
			this.setYRot(giro);
			this.setYHeadRot(giro);
			this.setYBodyRot(giro);
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return this.ve.test(j) && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** El gato blanco de Minecraft, que solo hace lo que se le manda. */
	static final class Gato extends Cat {
		Gato(ServerLevel nivel, String etiqueta) {
			super(EntityTypes.CAT, nivel);
			try {
				this.load(TagValueInput.create(ProblemReporter.DISCARDING, nivel.registryAccess(), TagParser.parseCompoundFully(
					"{variant:\"minecraft:white\",NoAI:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"" + etiqueta + "\"]}"
				)));
			} catch (CommandSyntaxException e) {
				throw new IllegalStateException(e);
			}
		}

		void mirar(float giro) {
			this.setYRot(giro);
			this.setYHeadRot(giro);
			this.setYBodyRot(giro);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	static Transformation forma(float x, float y, float z, Quaternionf giro, float ancho, float alto, float fondo) {
		return new Transformation(new Vector3f(x, y, z), giro, new Vector3f(ancho, alto, fondo), null);
	}

	static Transformation forma(float x, float y, float z, Quaternionf giro, float escala) {
		return forma(x, y, z, giro, escala, escala, escala);
	}

	static int color(String hex) {
		return Integer.parseInt(hex.substring(1), 16);
	}
}
