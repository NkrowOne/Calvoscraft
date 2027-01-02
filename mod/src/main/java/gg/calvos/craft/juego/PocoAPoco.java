package gg.calvos.craft.juego;

import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * Coloca una plantilla grande repartida entre varios tics. Pone los mismos bloques y en el mismo orden que de una vez, pero
 * solo {@link #PORCION} en cada llamada: diez mil de golpe detienen el servidor más de una décima de segundo, y eso lo nota
 * todo el que esté conectado, no solo quien juega. La plantilla se lee antes en otro hilo, porque leerla también cuesta.
 *
 * <p>Lo que ya está puesto no cuenta ni se toca, y hay dos cosas que tampoco se colocan, porque era lo que más costaba al
 * rehacer un escenario y no dejan nada distinto:
 * <ul>
 * <li>Una hoja que solo se distingue por la distancia al tronco que anota. Las plantillas las guardan todas con la misma y
 * el juego la recalculaba después, una a una, en decenas de miles de hojas. Esa distancia ni se ve ni cambia nada.
 * <li>La grava o la arena que no tienen nada firme debajo, ni en la plantilla ni en el mundo, como el lecho del lago que rodea
 * la fortaleza: caían al vacío, miles de bloques convertidos en criaturas, y el agua volvía a ocupar su sitio.
 * </ul>
 *
 * <p>Da lo mismo que colocarla de una vez mientras, en la misma plantilla, ningún bloque que pueda llenarse de agua (escaleras,
 * losas, vallas) toque una fuente de agua, ni un bloque que cae se apoye en uno que no sea un cubo entero: los dos pueden
 * llegar en porciones distintas. Hoy no pasa en ninguna.
 */
final class PocoAPoco {
	/** Bloques que se colocan en cada tic: de 15 a 20 ms. */
	private static final int PORCION = 1500;

	final Identifier cual;
	private final ServerLevel nivel;
	private final BlockPos esquina;
	private final CompletableFuture<?> leyendo;
	/** Por cuál de los bloques de la caja que se está colocando se va, en el orden de la plantilla. */
	private int voy;
	/** De cada columna de la plantilla, la altura de su bloque firme más bajo: lo que cae, por debajo de él no encuentra apoyo. */
	private int[] firme;

	PocoAPoco(ServerLevel nivel, Identifier cual, BlockPos esquina) {
		this.nivel = nivel;
		this.cual = cual;
		this.esquina = esquina;
		var plantillas = nivel.getServer().getStructureTemplateManager();
		this.leyendo = CompletableFuture.runAsync(() -> plantillas.get(cual), Util.ioPool());
	}

	/** Si ya está en memoria y se puede colocar sin esperar al disco. */
	boolean leida() {
		return this.leyendo.isDone();
	}

	Vec3i mide() {
		return this.plantilla().getSize();
	}

	/**
	 * Pone la porción siguiente de lo que cae en esa caja; sin caja, de la plantilla entera. La primera llamada solo repasa la
	 * plantilla y no coloca nada. Las criaturas de la plantilla, si las tiene, entran con la primera porción de cada caja.
	 *
	 * @return si con esta queda completa
	 */
	boolean pone(BoundingBox caja) {
		StructureTemplate plantilla = this.plantilla();
		if (this.firme == null) {
			Vec3i mide = plantilla.getSize();
			this.firme = new int[mide.getX() * mide.getZ()];
			Arrays.fill(this.firme, Integer.MAX_VALUE);
			plantilla.placeInWorld(this.nivel, this.esquina, this.esquina, new StructurePlaceSettings().setKnownShape(true).setIgnoreEntities(true).addProcessor(new Repaso(mide.getZ())), this.nivel.getRandom(), Block.UPDATE_CLIENTS);
			return false;
		}
		Porcion porcion = new Porcion(caja, this.voy, plantilla.getSize().getZ());
		plantilla.placeInWorld(this.nivel, this.esquina, this.esquina, new StructurePlaceSettings().setKnownShape(true).setIgnoreEntities(this.voy > 0).setBoundingBox(caja).addProcessor(porcion), this.nivel.getRandom(), Block.UPDATE_CLIENTS);
		this.voy = porcion.vistos > porcion.hasta ? porcion.hasta : 0;
		return this.voy == 0;
	}

	private int columna(BlockPos sitio, int fondo) {
		return (sitio.getX() - this.esquina.getX()) * fondo + sitio.getZ() - this.esquina.getZ();
	}

	private StructureTemplate plantilla() {
		return this.nivel.getServer().getStructureTemplateManager().get(this.cual).orElseThrow();
	}

	/** Anota dónde empieza lo firme en cada columna de la plantilla, sin colocar nada. */
	private final class Repaso implements StructureProcessor {
		private final int fondo;

		private Repaso(int fondo) {
			this.fondo = fondo;
		}

		@Override
		public StructureTemplate.StructureBlockInfo processBlock(LevelReader nivel, BlockPos destino, BlockPos referencia, BlockPos enPlantilla, StructureTemplate.StructureBlockInfo bloque, StructurePlaceSettings ajustes) {
			BlockState estado = bloque.state();
			if (!FallingBlock.isFree(estado) && !(estado.getBlock() instanceof FallingBlock)) {
				int i = PocoAPoco.this.columna(bloque.pos(), this.fondo);
				PocoAPoco.this.firme[i] = Math.min(PocoAPoco.this.firme[i], bloque.pos().getY());
			}
			return null;
		}

		@Override
		public MapCodec<? extends StructureProcessor> codec() {
			return MapCodec.unit(this);
		}
	}

	/** Deja pasar solo los bloques que tocan esta vez, contados en el orden en que la plantilla los coloca. */
	private final class Porcion implements StructureProcessor {
		private final BoundingBox caja;
		private final int desde, fondo;
		/** Cuántos bloques de la caja han pasado por aquí, hasta cuál se ha mirado y cuántos se colocan. */
		private int vistos, hasta, puestos;

		private Porcion(BoundingBox caja, int desde, int fondo) {
			this.caja = caja;
			this.desde = desde;
			this.hasta = desde;
			this.fondo = fondo;
		}

		@Override
		public StructureTemplate.StructureBlockInfo processBlock(LevelReader nivel, BlockPos destino, BlockPos referencia, BlockPos enPlantilla, StructureTemplate.StructureBlockInfo bloque, StructurePlaceSettings ajustes) {
			if (this.caja != null && !this.caja.isInside(bloque.pos())) {
				return null;
			}
			int i = this.vistos++;
			if (i < this.desde || this.puestos >= PORCION) {
				return null;
			}
			this.hasta = i + 1;
			if (this.sobra(nivel, bloque)) {
				return null;
			}
			this.puestos++;
			return bloque;
		}

		/** Si colocarlo no dejaría nada distinto. El que lleva datos propios se coloca siempre. */
		private boolean sobra(LevelReader nivel, StructureTemplate.StructureBlockInfo bloque) {
			if (bloque.nbt() != null) {
				return false;
			}
			BlockState va = bloque.state(), hay = nivel.getBlockState(bloque.pos());
			if (hay == va) {
				return true;
			}
			if (va.getBlock() instanceof LeavesBlock && hay.is(va.getBlock()) && hay.setValue(LeavesBlock.DISTANCE, va.getValue(LeavesBlock.DISTANCE)) == va) {
				return true;
			}
			return va.getBlock() instanceof FallingBlock && this.alVacio(nivel, bloque.pos());
		}

		/** Si caería hasta el fondo: la plantilla no trae nada firme debajo y en el mundo tampoco lo hay. */
		private boolean alVacio(LevelReader nivel, BlockPos sitio) {
			if (sitio.getY() > PocoAPoco.this.firme[PocoAPoco.this.columna(sitio, this.fondo)]) {
				return false;
			}
			BlockPos.MutableBlockPos debajo = sitio.mutable();
			for (int y = sitio.getY() - 1; y >= nivel.getMinY(); y--) {
				if (!FallingBlock.isFree(nivel.getBlockState(debajo.setY(y)))) {
					return false;
				}
			}
			return true;
		}

		@Override
		public MapCodec<? extends StructureProcessor> codec() {
			return MapCodec.unit(this);
		}
	}
}
