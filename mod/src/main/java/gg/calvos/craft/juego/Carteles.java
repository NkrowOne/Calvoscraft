package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Plano;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;

/** Cartel de cada parcela con su número y su dueño. */
public final class Carteles {
	private static final BlockState MADERA = Boceto.bloque("minecraft:dark_oak_sign[rotation=0]");
	private static final Map<BlockPos, Plano.Parcela> SITIOS = Plano.PARCELAS.stream().collect(Collectors.toUnmodifiableMap(Plano.Parcela::cartel, Function.identity()));

	private Carteles() {
	}

	/** La parcela cuyo cartel está ahí, o null. */
	public static Plano.Parcela en(BlockPos pos) {
		return SITIOS.get(pos);
	}

	/** Lo reescribe con el dueño que tenga ahora. */
	public static void renovar(LevelAccessor nivel, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		escribir(nivel, p, t == null ? null : Parcelas.nombre(t.dueno));
	}

	/** @param dueno nombre del dueño, o null si está libre */
	public static void escribir(LevelAccessor nivel, Plano.Parcela p, String dueno) {
		if (nivel.getBlockState(p.cartel()) != MADERA) {
			nivel.setBlock(p.cartel(), MADERA, Block.UPDATE_CLIENTS);
		}
		if (!(nivel.getBlockEntity(p.cartel()) instanceof SignBlockEntity cartel)) {
			return;
		}
		String medida = p.tamano().nombre + " " + p.lado() + "×" + p.lado();
		String[] lineas = dueno == null
			? new String[] {"&fParcela " + p.id(), "&a&lLIBRE", "&f" + medida, p.tamano().precio == 0 ? "&eGratis" : "&e" + p.tamano().precio + " monedas"}
			: new String[] {"&fParcela " + p.id(), "", "&6&l" + dueno, ""};
		SignText.Mutable t = SignText.EMPTY.asMutable();
		for (int i = 0; i < 4; i++) {
			t.setLine(i, lineas[i].isEmpty() ? Component.empty() : Texto.de(lineas[i]));
		}
		t.setTextGlowing(true);
		cartel.setText(t.asImmutable(), SignTextSlot.FRONT);
		cartel.setText(t.asImmutable(), SignTextSlot.BACK);
		cartel.setWaxed(true);
		cartel.setChanged();
		if (nivel instanceof Level l) {
			l.sendBlockUpdated(p.cartel(), cartel.getBlockState(), cartel.getBlockState(), Block.UPDATE_CLIENTS);
		}
	}
}
