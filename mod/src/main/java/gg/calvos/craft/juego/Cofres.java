package gg.calvos.craft.juego;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEventPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Los cofres de las parcelas son como dos cofres distintos. El bloque guarda lo creado, y aquí va lo que se deja en ese mismo cofre en supervivencia: en cada modo solo se ve lo suyo.
 * No va en los datos del bloque, que en modo creativo se pueden copiar, sino en world/calvoscraft/cofres.dat. Se escribe a la vez que el inventario de quien lo ha tocado.
 */
public final class Cofres {
	private static final int FILAS = 3;
	/** El único mueble con cajones, y sus filas. */
	private static final Identifier MUEBLE = Identifier.parse("tsa:darkoak_chest");
	private static final int FILAS_MUEBLE = 4;
	/** Cada cuánto se guarda si alguien lo tiene abierto, y se mira si falta algún cofre. */
	private static final int CADA = 100;

	private record Guardado(long pos, List<ItemStackWithSlot> objetos) {
		static final Codec<Guardado> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("pos").forGetter(Guardado::pos), Baul.tolerante(ItemStackWithSlot.CODEC).fieldOf("objetos").forGetter(Guardado::objetos)
		).apply(i, Guardado::new));
	}

	private record Envio(UUID para, List<ItemStack> objetos) {
		static final Codec<Envio> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("para").forGetter(Envio::para), Baul.tolerante(ItemStack.CODEC).fieldOf("objetos").forGetter(Envio::objetos)
		).apply(i, Envio::new));
	}

	private record Datos(List<Guardado> cofres, List<Envio> envios) {
		static final Codec<Datos> CODEC = RecordCodecBuilder.create(i -> i.group(
			Guardado.CODEC.listOf().fieldOf("cofres").forGetter(Datos::cofres), Envio.CODEC.listOf().fieldOf("envios").forGetter(Datos::envios)
		).apply(i, Datos::new));
	}

	/** Lo de supervivencia de un cofre; en los dobles, de cada mitad. Solo hay uno por sitio, lo abran cuantos lo abran. */
	private static final class Lado extends SimpleContainer {
		final BlockPos pos;
		final Set<ServerPlayer> mirando = new HashSet<>();

		Lado(BlockPos pos, int huecos) {
			super(huecos);
			this.pos = pos;
		}

		@Override
		public void setChanged() {
			super.setChanged();
			sucio = true;
		}

		@Override
		public boolean stillValid(Player j) {
			return LADOS.get(this.pos) == this && j instanceof ServerPlayer sp && puede(sp, this.pos) && filas(j.level().getBlockState(this.pos)) * 9 == this.getContainerSize()
				&& j.isWithinBlockInteractionRange(this.pos, 4.0);
		}

		@Override
		public void startOpen(ContainerUser quien) {
			if (quien instanceof ServerPlayer j && this.mirando.add(j) && this.mirando.size() == 1) {
				tapa(j.level(), this.pos, true);
			}
		}

		@Override
		public void stopOpen(ContainerUser quien) {
			if (quien instanceof ServerPlayer j && this.mirando.remove(j)) {
				if (this.mirando.isEmpty()) {
					tapa(j.level(), this.pos, false);
				}
				asentar(j);
			}
		}

		List<ItemStackWithSlot> objetos() {
			return IntStream.range(0, this.getContainerSize()).filter(i -> !this.getItem(i).isEmpty()).mapToObj(i -> new ItemStackWithSlot(i, this.getItem(i))).toList();
		}
	}

	private static final Map<BlockPos, Lado> LADOS = new HashMap<>();
	/** Lo que había en cofres que ya no están, para el baúl de su dueño cuando entre. */
	private static final Map<UUID, List<ItemStack>> ENVIOS = new HashMap<>();
	private static boolean sucio;
	private static Path archivo;

	private Cofres() {
	}

	// --- El archivo -----------------------------------------------------------------------------------

	public static void cargar(MinecraftServer servidor) {
		archivo = servidor.getWorldPath(LevelResource.ROOT).resolve("calvoscraft/cofres.dat");
		LADOS.clear();
		ENVIOS.clear();
		sucio = false;
		if (!Files.exists(archivo)) {
			return;
		}
		// Como en Parcelas: seguir con un archivo dañado borraría lo de todos al guardar.
		try {
			Datos d = Datos.CODEC.parse(formato(servidor), NbtIo.readCompressed(archivo, NbtAccounter.unlimitedHeap())).getOrThrow(IOException::new);
			for (Guardado g : d.cofres) {
				BlockPos pos = BlockPos.of(g.pos);
				Lado l = new Lado(pos, g.objetos.stream().anyMatch(o -> o.slot() >= FILAS * 9) ? FILAS_MUEBLE * 9 : FILAS * 9);
				g.objetos.stream().filter(o -> o.isValidInContainer(l.getContainerSize())).forEach(o -> l.setItem(o.slot(), o.stack()));
				LADOS.put(pos, l);
			}
			d.envios.forEach(e -> ENVIOS.computeIfAbsent(e.para, x -> new ArrayList<>()).addAll(e.objetos));
			sucio = false;
		} catch (IOException | RuntimeException e) {
			throw new IllegalStateException("No se puede leer " + archivo + "; restaura el de una copia antes de arrancar", e);
		}
	}

	private static DynamicOps<Tag> formato(MinecraftServer servidor) {
		return servidor.registryAccess().createSerializationContext(NbtOps.INSTANCE);
	}

	private static void escribir() {
		Datos d = new Datos(
			LADOS.values().stream().filter(l -> !l.isEmpty()).map(l -> new Guardado(l.pos.asLong(), l.objetos())).toList(),
			ENVIOS.entrySet().stream().map(e -> new Envio(e.getKey(), e.getValue())).toList()
		);
		try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
			NbtIo.writeCompressed((CompoundTag) Datos.CODEC.encodeStart(formato(CalvosCraft.servidor()), d).getOrThrow(IOException::new), bytes);
			Archivos.escribir(archivo, bytes.toByteArray());
			sucio = false;
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se han podido guardar los cofres de supervivencia", e);
		}
	}

	/** Los cofres y los inventarios de quienes los usan, seguidos: un corte no puede dejar un objeto en los dos sitios ni en ninguno. */
	private static void asentar(ServerPlayer cierra) {
		if (!sucio) {
			return;
		}
		Set<ServerPlayer> todos = new HashSet<>();
		LADOS.values().forEach(l -> todos.addAll(l.mirando));
		if (cierra != null) {
			todos.add(cierra);
		}
		todos.forEach(Mercado::asentar);
		escribir();
	}

	public static void cerrar() {
		asentar(null);
	}

	// --- Usarlos --------------------------------------------------------------------------------------

	/** Las filas de este cofre, barril o caja, o 0 si no es ninguno. */
	private static int filas(BlockState b) {
		return b.getBlock() instanceof ChestBlock || b.getBlock() instanceof BarrelBlock || b.getBlock() instanceof ShulkerBoxBlock ? FILAS
			: BuiltInRegistries.BLOCK.getKey(b.getBlock()).equals(MUEBLE) ? FILAS_MUEBLE : 0;
	}

	/** El dueño y sus amigos, en supervivencia. */
	private static boolean puede(ServerPlayer j, BlockPos p) {
		if (j.level().dimension() != Level.OVERWORLD || j.isSpectator() || Obra.activa(j) || Proteccion.libre(j) || !Sesion.iniciada(j)) {
			return false;
		}
		int zona = Plano.zona(p.getX(), p.getZ());
		// Las de antes del modo creativo tienen todavía lo de supervivencia en el propio bloque (ver Mudanza).
		return zona > 0 && Parcelas.puede(zona, j.getUUID()) && Parcelas.titulo(zona).creativa;
	}

	/** @return si era un cofre de una parcela suya y se ha abierto */
	static boolean abrir(ServerPlayer j, BlockPos pos) {
		BlockState b = j.level().getBlockState(pos);
		int filas = filas(b);
		if (filas == 0 || !puede(j, pos)) {
			return false;
		}
		Container dentro = lado(pos, filas);
		// El nombre completo de algunos no cabe en la ventana.
		String nombre = b.getBlock() instanceof BarrelBlock ? "Barril" : b.getBlock() instanceof ShulkerBoxBlock ? "Caja" : "Cofre";
		if (b.getBlock() instanceof ChestBlock && b.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			BlockPos otra = ChestBlock.getConnectedBlockPos(pos, b);
			if (j.level().getBlockState(otra).is(b.getBlock())) {
				// La mitad derecha va arriba, como en el cofre normal.
				boolean derecha = b.getValue(ChestBlock.TYPE) == ChestType.RIGHT;
				dentro = new CompoundContainer(lado(derecha ? pos : otra, filas), lado(derecha ? otra : pos, filas));
				nombre = "Cofre grande";
				filas *= 2;
			}
		}
		Container cual = dentro;
		int altas = filas;
		String titulo = nombre + "&8 · Supervivencia";
		Obra.quedarse(j); // Si deja aquí todo lo que lleva, no pasa a modo creativo al cerrar.
		j.openMenu(new SimpleMenuProvider(
			(id, inventario, quien) -> b.getBlock() instanceof ShulkerBoxBlock ? new ShulkerBoxMenu(id, inventario, cual) : new ChestMenu(menu(altas), id, inventario, cual, altas),
			Texto.de(titulo)
		));
		return true;
	}

	private static MenuType<ChestMenu> menu(int filas) {
		return filas == FILAS ? MenuType.GENERIC_9x3 : filas == FILAS_MUEBLE ? MenuType.GENERIC_9x4 : MenuType.GENERIC_9x6;
	}

	private static Lado lado(BlockPos pos, int filas) {
		Lado l = LADOS.get(pos);
		if (l == null || l.getContainerSize() != filas * 9) {
			Lado nuevo = new Lado(pos.immutable(), filas * 9);
			if (l != null) { // Había otra clase de cofre en este sitio.
				List<ItemStack> sobra = new ArrayList<>();
				for (ItemStack i : l.removeAllItems()) {
					ItemStack resto = nuevo.addItem(i);
					if (!resto.isEmpty()) {
						sobra.add(resto);
					}
				}
				enviar(Parcelas.titulo(Plano.zona(pos.getX(), pos.getZ())).dueno, sobra);
			}
			LADOS.put(nuevo.pos, nuevo);
			return nuevo;
		}
		return l;
	}

	/** Solo lo ven los jugadores: el bloque no se entera, porque para él sigue cerrado. */
	private static void tapa(ServerLevel nivel, BlockPos pos, boolean abre) {
		BlockState b = nivel.getBlockState(pos);
		boolean barril = b.getBlock() instanceof BarrelBlock, caja = b.getBlock() instanceof ShulkerBoxBlock;
		SoundEvent suena = barril ? abre ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE
			: caja ? abre ? SoundEvents.SHULKER_BOX_OPEN : SoundEvents.SHULKER_BOX_CLOSE
			: abre ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE;
		if (!(b.getBlock() instanceof ChestBlock) || b.getValue(ChestBlock.TYPE) != ChestType.LEFT) { // En los dobles suena una mitad.
			nivel.playSound(null, pos, suena, SoundSource.BLOCKS, 0.5F, 0.95F);
		}
		if (caja || b.getBlock() instanceof ChestBlock) {
			CalvosCraft.servidor().getPlayerList().broadcast(null, pos.getX(), pos.getY(), pos.getZ(), 64, nivel.dimension(), new ClientboundBlockEventPacket(pos, b.getBlock(), 1, abre ? 1 : 0));
		}
	}

	// --- Cuando el cofre deja de estar ----------------------------------------------------------------

	/** Un cofre con cosas de supervivencia no se rompe en modo creativo. @return si no puede, y ya se lo ha dicho */
	static boolean impideRomper(Player j, Level nivel, BlockPos pos) {
		Lado l = nivel.dimension() == Level.OVERWORLD ? LADOS.get(pos) : null;
		if (l == null || l.isEmpty()) {
			return false;
		}
		if (j instanceof ServerPlayer sp) {
			sp.sendSystemMessage(Texto.de("&fAntes de romperlo, vacíalo en supervivencia"), true);
		}
		return true;
	}

	/** Lo de supervivencia de una parcela que se deja pasa al baúl de su dueño. */
	static void desalojar(Plano.Parcela p, UUID dueno) {
		recoger(dueno, LADOS.values().stream().filter(l -> Plano.zona(l.pos.getX(), l.pos.getZ()) == p.id()).toList());
		entregar(CalvosCraft.servidor().getPlayerList().getPlayer(dueno));
		if (sucio) {
			escribir();
		}
	}

	private static void recoger(UUID dueno, List<Lado> lados) {
		List<ItemStack> cosas = new ArrayList<>();
		for (Lado l : lados) {
			cosas.addAll(l.removeAllItems());
			LADOS.remove(l.pos);
		}
		enviar(dueno, cosas);
	}

	private static void enviar(UUID dueno, List<ItemStack> cosas) {
		if (!cosas.isEmpty()) {
			ENVIOS.computeIfAbsent(dueno, x -> new ArrayList<>()).addAll(cosas);
			sucio = true;
		}
	}

	private static void entregar(ServerPlayer j) {
		if (j == null || !Sesion.iniciada(j) || !j.isAlive()) {
			return;
		}
		List<ItemStack> cosas = ENVIOS.remove(j.getUUID());
		if (cosas == null) {
			return;
		}
		Baul.recibir(j, cosas);
		sucio = true;
		asentar(j);
		j.sendSystemMessage(
			Texto.aviso("&fLo que guardabas en los cofres en supervivencia está ahora en tu baúl. ").append(Texto.boton("&e[Abrir mi baúl]", "/baul", "&7Desde cualquier punto de la ciudad"))
		);
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		// Cofres que ha quitado un administrador o una herramienta, sin pasar por impideRomper.
		ServerLevel nivel = servidor.overworld();
		for (Lado l : List.copyOf(LADOS.values())) {
			if (!l.mirando.isEmpty() || !nivel.isLoaded(l.pos)) {
				continue;
			}
			if (l.isEmpty()) {
				LADOS.remove(l.pos);
			} else if (filas(nivel.getBlockState(l.pos)) == 0) {
				Parcelas.Titulo t = Parcelas.titulo(Plano.zona(l.pos.getX(), l.pos.getZ()));
				if (t != null) {
					recoger(t.dueno, List.of(l));
				}
			}
		}
		if (!ENVIOS.isEmpty()) {
			servidor.getPlayerList().getPlayers().forEach(Cofres::entregar);
		}
		asentar(null);
	}
}
