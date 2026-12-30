package gg.calvos.craft.juego;

import com.mojang.math.Axis;
import eu.pb4.polymer.core.api.block.PolymerBlock;
import eu.pb4.polymer.virtualentity.api.BlockWithElementHolder;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.attachment.BlockBoundAttachment;
import eu.pb4.polymer.virtualentity.api.elements.ItemDisplayElement;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.ParcelasBedrock;
import gg.calvos.craft.ciudad.Plano;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.context.PacketContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * El baúl morado de la entrada de cada parcela. Al abrirlo guarda el inventario completo y empieza el modo creativo; al abrirlo otra vez, lo devuelve.
 * El bloque es solo la puerta: lo guardado va en el archivo de cada jugador (ver {@link Obra}), así que cada uno encuentra lo suyo.
 */
public final class BaulMorado extends Block implements PolymerBlock, BlockWithElementHolder {
	private static final int ABIERTO = 18;
	private static final Map<BlockPos, Plano.Parcela> SITIOS = Plano.PARCELAS.stream().collect(Collectors.toUnmodifiableMap(Plano.Parcela::baul, Function.identity()));

	private BaulMorado(Properties p) {
		super(p);
	}

	public static void registrar() {
		ResourceKey<Block> clave = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "baul_morado"));
		Registry.register(BuiltInRegistries.BLOCK, clave, new BaulMorado(BlockBehaviour.Properties.of().setId(clave).noOcclusion().noLootTable().strength(-1, 3600000)));
	}

	/** La parcela cuyo baúl está ahí, o null. */
	static Plano.Parcela en(BlockPos pos) {
		return SITIOS.get(pos);
	}

	/** Levanta la tapa un momento. */
	static void abrir(ServerLevel nivel, Plano.Parcela p) {
		nivel.playSound(null, p.baul(), SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 1.1F);
		BlockBoundAttachment aqui = BlockBoundAttachment.get(nivel, p.baul());
		if (aqui != null && aqui.holder() instanceof Dibujo d) {
			d.abrir(p);
		}
	}

	@Override
	public BlockState getPolymerBlockState(BlockState estado, PacketContext quien) {
		return Blocks.BARRIER.defaultBlockState();
	}

	@Override
	public ElementHolder createElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		return new Dibujo();
	}

	@Override
	public boolean tickElementHolder(ServerLevel nivel, BlockPos pos, BlockState estado) {
		return true;
	}

	/** El cuerpo y la tapa, que gira por detrás. Las medidas son las de herramientas/generar_baul.py. */
	private static final class Dibujo extends ElementHolder {
		private final ItemDisplayElement tapa;
		private int queda;
		private Plano.Parcela parcela;

		Dibujo() {
			this.pieza("cuerpo", new Vec3(0, -0.5, 0)).setShadowRadius(0.55F);
			this.tapa = this.pieza("tapa", new Vec3(0, -0.5 + 9 / 16.0, -7 / 16.0));
			this.tapa.setInterpolationDuration(6);
		}

		private ItemDisplayElement pieza(String modelo, Vec3 sitio) {
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, "baul/" + modelo));
			i.set(DataComponents.ITEM_NAME, Component.literal("Baúl morado"));
			ItemDisplayElement e = new ItemDisplayElement(i);
			e.setOffset(sitio);
			e.setBrightness(new Brightness(11, 15));
			return this.addElement(e);
		}

		private void girar(float grados) {
			this.tapa.setLeftRotation(Axis.XP.rotationDegrees(grados));
			this.tapa.startInterpolation();
		}

		void abrir(Plano.Parcela p) {
			this.parcela = p;
			ParcelasBedrock.abrir(p, true);
			this.queda = ABIERTO;
			this.girar(-75);
		}

		@Override
		protected void onTick() {
			if (this.queda > 0 && --this.queda == 0) {
				this.girar(0);
				ParcelasBedrock.abrir(this.parcela, false);
			}
		}
	}
}
