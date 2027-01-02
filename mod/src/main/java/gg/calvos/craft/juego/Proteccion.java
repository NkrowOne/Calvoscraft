package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Campeon;
import gg.calvos.craft.ciudad.Estatua;
import gg.calvos.craft.ciudad.Fiera;
import gg.calvos.craft.ciudad.Ivy;
import gg.calvos.craft.ciudad.MesasCasino;
import gg.calvos.craft.ciudad.Postes;
import gg.calvos.craft.ciudad.Recreativa;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.SalaFiestas;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.ciudad.Vida;
import gg.calvos.craft.mixin.BlockItemAccessor;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CushionItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.NameTagItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Dentro de la muralla solo se toca lo propio y nadie hace daño a nadie. */
public final class Proteccion {
	/** Cuatro chunks. */
	private static final int FRANJA = 64;
	/** El único mueble con cajones. */
	private static final Identifier COFRE_DE_MUEBLES = Identifier.parse("tsa:darkoak_chest");
	static final Identifier ANTES = Identifier.fromNamespaceAndPath(CalvosCraft.ID, "antes");
	/** Lienzos y estatuas del mod de decoración. */
	private static final Set<String> DE_PIE = Set.of("eu.pb4.polydecorations.item.CanvasItem", "eu.pb4.polydecorations.item.StatueItem");
	/** Lo que tarda en poder repetirse el mismo aviso. */
	private static final int REPETIR = 8 * 20;

	/** De cada jugador, cuándo se le dio cada aviso por última vez. */
	private static final Map<UUID, Map<String, Integer>> DICHOS = new HashMap<>();
	private static final ClipContext.Fluid[] MIRADAS = {ClipContext.Fluid.NONE, ClipContext.Fluid.SOURCE_ONLY, ClipContext.Fluid.ANY};

	private Proteccion() {
	}

	public static boolean ciudad(Level nivel, int x, int z) {
		return nivel.dimension() == Level.OVERWORLD && Plano.enCiudad(x, z);
	}

	public static boolean ciudad(Entity e) {
		return ciudad(e.level(), e.getBlockX(), e.getBlockZ());
	}

	/** La ciudad y las bases protegidas. */
	public static boolean guardada(Level nivel, int x, int z) {
		return ciudad(nivel, x, z) || Bases.hay(nivel, x, z);
	}

	public static boolean guardada(Entity e) {
		return guardada(e.level(), e.getBlockX(), e.getBlockZ());
	}

	/** Los endermen alcanzan bloques a dos pasos. */
	public static boolean juntoABase(Entity e) {
		int x = e.getBlockX(), z = e.getBlockZ();
		return Bases.hay(e.level(), x - 3, z - 3) || Bases.hay(e.level(), x + 3, z - 3) || Bases.hay(e.level(), x - 3, z + 3) || Bases.hay(e.level(), x + 3, z + 3);
	}

	/** Al tocar con el dedo, o con una espada en la mano, Bedrock dice que se golpea: con lo que atiende, vale lo mismo que usarlo. */
	private static boolean golpea(Player j) {
		return j instanceof ServerPlayer sp && Bedrock.es(sp) && !sp.isShiftKeyDown() && !Formularios.ocupado(sp);
	}

	/** Los bloques de la ciudad que abren algo nuestro. */
	static boolean atiende(ServerPlayer j, BlockPos pos) {
		return j.level().dimension() == Level.OVERWORLD && (atiendeATodos(pos) || BaulMorado.en(pos) != null);
	}

	/** Quienes contestan al tocarlos. */
	private static boolean atiende(Entity e) {
		return e.entityTags().contains(Ivy.ETIQUETA) || e.entityTags().contains(Vida.VECINO) || e.entityTags().contains(SalaFiestas.ATIENDE) || e.entityTags().contains(Noria.ETIQUETA) || e.entityTags().contains(Campeon.ETIQUETA) || Contrarreloj.de(e) != null || Estatua.de(e) != null || Postes.de(e) != null;
	}

	private static boolean atiendeATodos(BlockPos pos) {
		return Calvomatica.es(pos) || Mostrador.en(pos) != null || Postes.en(pos) != null || Suerte.en(pos) != null || Fiesta.en(pos) != null || Servicios.en(pos) != null;
	}

	/** Los administradores construyen en cualquier sitio si están en creativo o con /construir; si no, son uno más. */
	static boolean libre(Player j) {
		return (j.isCreative() || Construir.activo(j)) && !Obra.activa(j) && j instanceof ServerPlayer sp && sp.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static boolean puede(Player j, Level nivel, int x, int z) {
		if (nivel.dimension() == Juegos.MUNDO) {
			return libre(j);
		}
		if (!ciudad(nivel, x, z) || libre(j)) {
			Bases.Base b = Bases.en(nivel, x, z);
			return b == null || Bases.permite(b, j) || libre(j);
		}
		int zona = Plano.zona(x, z);
		return Obra.activa(j) && Obra.suya(j, zona);
	}

	/** Alrededor de la muralla no se construye ni se rompe, para que las bases queden repartidas por el mundo. En el globo de carga, tampoco. */
	private static boolean enFranja(Player j, BlockPos p) {
		return j instanceof ServerPlayer && (faltan(p) > 0 && j.level().dimension() == Level.OVERWORLD && !Plano.enCiudad(p.getX(), p.getZ()) || Carga.protege(j.level(), p)) && !libre(j);
	}

	private static int faltan(BlockPos p) {
		return Plano.MURALLA + FRANJA - Plano.radio(p.getX(), p.getZ());
	}

	/** La ciudad, la franja que la rodea, las bases protegidas, los escenarios de los juegos y el globo de carga. */
	public static boolean aPruebaDeBombas(Level nivel, BlockPos p) {
		return nivel.dimension() == Juegos.MUNDO || nivel.dimension() == Level.OVERWORLD && faltan(p) > 0 || Bases.hay(nivel, p.getX(), p.getZ()) || Carga.protege(nivel, p);
	}

	/** Al ir a colocar algo. @return si está en la franja, y ya se lo ha dicho */
	public static boolean franja(Player j, BlockPos p) {
		return franja(j, p, true);
	}

	/** @param avisa si hay que decírselo */
	private static boolean franja(Player j, BlockPos p, boolean avisa) {
		if (!enFranja(j, p)) {
			return false;
		}
		if (!avisa) {
			reenviar(j);
			return true;
		}
		if (Carga.protege(j.level(), p)) {
			alColocar(j, "globo", "&fNo puedes construir ni romper junto al globo de carga");
			reenviar(j);
			return true;
		}
		int faltan = faltan(p);
		alColocar(j, "franja", "&fZona protegida. Aléjate &e" + faltan + (faltan == 1 ? " bloque" : " bloques") + " &fpara construir o romper");
		reenviar(j);
		return true;
	}

	/** Un aviso no se repite en clics seguidos, aunque se alterne con otros; uno distinto sale al momento. */
	static void decir(ServerPlayer j, String cual, String texto) {
		int ahora = CalvosCraft.servidor().getTickCount();
		Map<String, Integer> dichos = DICHOS.computeIfAbsent(j.getUUID(), id -> new HashMap<>());
		dichos.values().removeIf(cuando -> ahora - cuando >= REPETIR);
		if (dichos.putIfAbsent(cual, ahora) == null) {
			j.sendSystemMessage(Texto.de(texto), true);
		}
	}

	/** Lo de la mano izquierda también se intenta colocar al hacer clic con la derecha vacía o con una herramienta: entonces no se avisa, porque nadie iba a construir. */
	private static void alColocar(Player j, String cual, String texto) {
		if (j instanceof ServerPlayer sp && coloca(j.getMainHandItem())) {
			decir(sp, cual, texto);
		}
	}

	public static void olvidar(UUID id) {
		DICHOS.remove(id);
	}

	/** Lo que se coloca en el mundo: bloques, cubos llenos, cuadros, soportes, barcas, vagonetas y huevos. Con otra cosa en la mano no se avisa: nadie iba a construir. */
	private static boolean coloca(ItemStack i) {
		Item cual = i.getItem();
		return cual instanceof BlockItem || cual instanceof BucketItem && cual != Items.BUCKET || cual instanceof BoatItem || cual instanceof MinecartItem
			|| cual instanceof SpawnEggItem || cual instanceof EndCrystalItem || decoracion(cual);
	}

	/** Lo que se puede quitar en la franja: tumbas y fuego. */
	private static boolean deTodos(BlockState b) {
		return b.is(BlockTags.FIRE) || tumba(b);
	}

	private static boolean tumba(BlockState b) {
		return BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace().equals("universal_graves");
	}

	/** Herramientas que cambian un bloque sin romperlo: descortezan, labran, hacen caminos o prenden fuego. */
	private static boolean transforma(ItemStack i) {
		return i.is(ItemTags.AXES) || i.is(ItemTags.HOES) || i.is(ItemTags.SHOVELS) || i.is(Items.FLINT_AND_STEEL) || i.is(Items.FIRE_CHARGE) || i.is(Items.BONE_MEAL);
	}

	/** Última comprobación al poner un bloque, venga de donde venga la orden. @return si no puede, y ya se lo ha dicho */
	public static boolean impideColocar(BlockPlaceContext donde, Block bloque) {
		Player j = donde.getPlayer();
		BlockPos p = donde.getClickedPos();
		if (enFranja(j, p)) {
			return franja(j, p, cabe(donde));
		}
		if (!(j instanceof ServerPlayer)) {
			return false;
		}
		// La cabecera de la cama ocupa el bloque siguiente.
		BlockPos otro = bloque instanceof AbstractBedBlock ? p.relative(donde.getHorizontalDirection()) : p;
		if (puede(j, donde.getLevel(), p) && puede(j, donde.getLevel(), otro)) {
			if (mueve(bloque) && deVisitaEnMazmorra(j, p)) {
				alColocar(j, "mazmorra", "&cNo puedes colocar ese bloque debajo de la base de otro jugador");
				reenviar(j);
				return true;
			}
			return false;
		}
		if (cabe(donde)) {
			avisar(j, puede(j, donde.getLevel(), p) ? otro : p);
		}
		reenviar(j);
		return true;
	}

	/** Si de verdad iba a colocarse ahí: con semillas sobre la acera, o con lo de la otra mano, no hay nada que avisar. */
	private static boolean cabe(BlockPlaceContext donde) {
		return donde.getHand() == InteractionHand.MAIN_HAND && donde.canPlace()
			&& !(donde.getItemInHand().getItem() instanceof BlockItem b && ((BlockItemAccessor) b).calvoscraft$comoQuedaria(donde) == null);
	}

	/** Un clic normal en un tocadiscos, una puerta o un cofre es para usarlos, no para colocar lo que se lleva en la mano. */
	private static boolean ibaAColocar(Player j, InteractionHand mano, BlockHitResult golpe, BlockState tocado) {
		ItemStack i = j.getItemInHand(mano);
		return mano == InteractionHand.MAIN_HAND && coloca(i) && (j.isShiftKeyDown() || !seUsa(tocado))
			&& (!(i.getItem() instanceof BlockItem) || cabe(new BlockPlaceContext(j, mano, i, golpe)));
	}

	/** Lo que mueve objetos o bloques, o da señal de redstone. */
	private static boolean mueve(Block b) {
		return b instanceof EntityBlock || b instanceof PistonBaseBlock || b instanceof TntBlock || b.defaultBlockState().isSignalSource();
	}

	private static boolean deVisitaEnMazmorra(Player j, BlockPos p) {
		return !libre(j) && Bases.ajeno(j.level(), p, j);
	}

	/** Lo que tocan los muebles y las herramientas de otros mods sin pasar por los avisos de Fabric. */
	public static boolean puedeTocar(Player j, BlockPos p) {
		return puede(j, j.level(), p) && !enFranja(j, p);
	}

	/**
	 * Monstruos y animales: dentro de su parcela, su dueño y quienes construyen en ella también pueden vencerlos en supervivencia; en el resto de la ciudad, nadie.
	 * Los vehículos traídos de fuera los recoge quien juega en supervivencia, y todo lo demás solo se rompe donde se puede construir.
	 */
	public static boolean puedeGolpear(Player j, Entity e) {
		if (!ciudad(e) || libre(j)) {
			Bases.Base b = Bases.en(e);
			return b == null || Bases.permite(b, j) || libre(j) || salvaje(e) || suyo(j, e) || Bases.comun(e.level(), e.blockPosition());
		}
		int zona = Plano.zona(e.getBlockX(), e.getBlockZ());
		boolean suya = zona > 0 && Parcelas.puede(zona, j.getUUID());
		return e instanceof Mob ? suya : Obra.deFuera(e) ? suya && !Obra.activa(j) : puede(j, e.level(), e.blockPosition());
	}

	/** Un monstruo que no es de nadie. */
	private static boolean salvaje(Entity e) {
		return e instanceof Enemy && !e.hasCustomName();
	}

	/** Su mascota o su montura. */
	private static boolean suyo(Player j, Entity e) {
		return e instanceof OwnableEntity o && o.getOwner() == j;
	}

	/** Las lanzas empujan y desmontan aunque no hagan daño. */
	public static boolean puedeEmpujar(Player j, Entity e) {
		return e instanceof Player ? !ciudad(e) && !ciudad(j) : puedeGolpear(j, e);
	}

	/** Los muebles que guardan algo se usan antes de llegar a UseBlock (ver MuebleQueGuardaMixin). */
	public static boolean puedeUsar(ServerPlayer j, BlockPos p) {
		return puede(j, j.level(), p);
	}

	private static boolean puede(Player j, Level nivel, BlockPos p) {
		return puede(j, nivel, p.getX(), p.getZ()) || !ciudad(nivel, p.getX(), p.getZ()) && Bases.comun(nivel, p);
	}

	/** Criaturas y proyectiles: los de un jugador pueden lo que él; los demás, solo dentro de su misma parcela y sin ser monstruos. */
	public static boolean puedeRomper(Entity quien, Level nivel, BlockPos p) {
		if (!ciudad(nivel, p.getX(), p.getZ())) {
			if (Carga.protege(nivel, p) && !(quien instanceof Player j && libre(j))) {
				return false;
			}
			if (!Bases.hay(nivel, p.getX(), p.getZ())) {
				return true;
			}
		}
		Entity autor = quien instanceof Projectile proyectil && proyectil.getOwner() != null ? proyectil.getOwner() : quien;
		if (autor instanceof Player j) {
			return puede(j, nivel, p);
		}
		int zona = Bases.zona(nivel, p.getX(), p.getZ());
		return (zona > 0 || zona < -1) && zona == Bases.zona(nivel, autor.getBlockX(), autor.getBlockZ()) && !(autor instanceof Enemy) && !(autor instanceof Projectile);
	}

	/** Solo al ir a colocar algo. */
	private static void avisar(Player j, BlockPos p) {
		Bases.Base b = Bases.en(j.level(), p.getX(), p.getZ());
		if (b != null) {
			alColocar(j, "base", Torretas.deQuien(b));
			if (j instanceof ServerPlayer sp && coloca(j.getMainHandItem())) {
				PiezaBase.observar(sp, b, p);
			}
			return;
		}
		int zona = Plano.zona(p.getX(), p.getZ());
		Parcelas.Titulo t = zona > 0 ? Parcelas.titulo(zona) : null;
		String pega = zona > 0 && t == null ? Parcelas.pega(j.getUUID(), Plano.PARCELAS.get(zona - 1)) : null;
		String texto = zona <= 0 ? "&fEsta zona es común y no se puede modificar. Construye en &e/parcela"
			: t != null && Parcelas.puede(zona, j.getUUID()) ? "&fPara construir, abre el baúl morado de la entrada o escribe &e/creativo"
			: t != null ? "&fParcela de &6" + Parcelas.nombre(t.dueno) + "&f. Para construir aquí, pídele permiso."
			: pega != null ? pega : "&aParcela libre. &fAbre su baúl morado para reclamarla.";
		alColocar(j, texto, texto);
	}

	/** Lo que se abre o se acciona con un clic, aunque no se lleve nada en la mano. */
	private static boolean seUsa(BlockState b) {
		return b.hasBlockEntity() || b.isSignalSource() || deVisita(b);
	}

	/** Cofres, barriles y cajas: guardan lo que se usa en modo creativo, y en supervivencia solo decoran. */
	private static boolean guarda(BlockState b) {
		return b.getBlock() instanceof ChestBlock || b.getBlock() instanceof BarrelBlock || b.getBlock() instanceof ShulkerBoxBlock
			|| conCajones(BuiltInRegistries.BLOCK.getKey(b.getBlock()));
	}

	private static boolean conCajones(Identifier mueble) {
		return mueble.equals(COFRE_DE_MUEBLES)
			|| mueble.getNamespace().equals("casa") && (mueble.getPath().startsWith("nevera_") || mueble.getPath().startsWith("cajonera_") || mueble.getPath().startsWith("armario_"))
			|| mueble.getNamespace().equals("farmersdelight") && (mueble.getPath().endsWith("_cabinet") || mueble.getPath().endsWith("_basket"));
	}

	/** Cosas que cualquiera puede usar de visita: puertas, botones y puestos de trabajo que no guardan nada. */
	private static boolean deVisita(BlockState b) {
		return b.is(BlockTags.WOODEN_DOORS) || b.is(BlockTags.FENCE_GATES) || b.is(BlockTags.WOODEN_TRAPDOORS) || b.is(BlockTags.BUTTONS)
			|| b.is(Blocks.CRAFTING_TABLE) || b.is(Blocks.ENDER_CHEST) || b.is(Blocks.BELL);
	}

	/** Tartas, calderos y lo que añaden los mods de cocina y bebidas. */
	private static boolean deCocina(BlockState b) {
		String de = BuiltInRegistries.BLOCK.getKey(b.getBlock()).getNamespace();
		return de.equals("farmersdelight") || de.equals("brewery") || b.is(Blocks.CAKE) || b.is(BlockTags.CANDLE_CAKES) || b.is(BlockTags.CAULDRONS);
	}

	public static void registrar() {
		PlayerBlockBreakEvents.BEFORE.register((nivel, j, pos, estado, be) -> {
			if (PiezaBase.es(estado) || Expositor.es(estado)) {
				return false; // Se retiran desde su menú.
			}
			boolean ok = (puede(j, nivel, pos) || tumba(estado) && Bases.hay(nivel, pos.getX(), pos.getZ())) && !(Obra.activa(j) && Obra.cimientos(nivel, pos));
			return ok && (deTodos(estado) || !enFranja(j, pos)) && !(j instanceof ServerPlayer sp && Miniaturas.romper(sp, pos, estado));
		});
		AttackBlockCallback.EVENT.register((j, nivel, mano, pos, cara) -> {
			if (j instanceof ServerPlayer sp && PiezaBase.es(nivel.getBlockState(pos))) {
				if (golpea(sp)) {
					PiezaBase.usar(sp, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), cara, pos, false));
				}
				return InteractionResult.FAIL;
			}
			if (j instanceof ServerPlayer sp && (Miniaturas.cancelar(sp) || Expositor.cancelar(sp))) {
				return InteractionResult.FAIL;
			}
			if (j instanceof ServerPlayer sp && Expositor.es(nivel.getBlockState(pos))) {
				if (golpea(sp)) {
					Expositor.tocar(sp, pos);
				} else if (!Bedrock.es(sp)) {
					Expositor.golpear(sp, pos);
				}
				return InteractionResult.FAIL;
			}
			if (nivel.isClientSide()) {
				return InteractionResult.PASS;
			}
			if (golpea(j) && !libre(j) && nivel.dimension() == Level.OVERWORLD && atiendeATodos(pos)) {
				UseBlockCallback.EVENT.invoker().interact(j, nivel, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), cara, pos, false));
				return InteractionResult.FAIL;
			}
			if (tumba(nivel.getBlockState(pos)) && Bases.hay(nivel, pos.getX(), pos.getZ())) {
				return InteractionResult.PASS;
			}
			return puede(j, nivel, pos) && (deTodos(nivel.getBlockState(pos)) || !enFranja(j, pos)) ? InteractionResult.PASS : InteractionResult.FAIL;
		});
		UseBlockCallback.EVENT.register(Proteccion::usar);
		// Los mods de cocina y bebidas atienden sus bloques en este mismo aviso, y antes: para ellos, la comprobación se adelanta.
		UseBlockCallback.EVENT.addPhaseOrdering(ANTES, Event.DEFAULT_PHASE);
		UseBlockCallback.EVENT.register(ANTES, (j, nivel, mano, golpe) -> !nivel.isClientSide() && !puede(j, nivel, golpe.getBlockPos()) && (deCocina(nivel.getBlockState(golpe.getBlockPos())) || nivel.dimension() == Level.OVERWORLD && Barra.en(golpe.getBlockPos()) != null) ? usar(j, nivel, mano, golpe) : InteractionResult.PASS);
		UseItemCallback.EVENT.register((j, nivel, mano) -> {
			if (!nivel.isClientSide() && sinVetados(j, mano)) {
				return InteractionResult.FAIL;
			}
			// Con una espada, Bedrock no dice qué bloque se toca, solo que se usa: se mira a cuál apunta.
			if (j instanceof ServerPlayer sp && mano == InteractionHand.MAIN_HAND && Bedrock.es(sp) && sp.getItemInHand(mano).is(ItemTags.SWORDS)
				&& sp.pick(sp.blockInteractionRange(), 1, false) instanceof BlockHitResult golpe && golpe.getType() == HitResult.Type.BLOCK && atiende(sp, golpe.getBlockPos())) {
				return UseBlockCallback.EVENT.invoker().interact(j, nivel, mano, golpe);
			}
			// Cubos, barcas y huevos se colocan sin pasar por UseBlock.
			if (nivel.isClientSide() || puede(j, nivel, j.blockPosition()) && mirando(j, nivel)) {
				return InteractionResult.PASS;
			}
			ItemStack enMano = j.getItemInHand(mano);
			if (Obra.activa(j) && !Obra.suya(j, Plano.zona(j.getBlockX(), j.getBlockZ()))) {
				reenviar(j); // Asomado fuera de la parcela solo se colocan bloques: nada de lanzar cosas a la calle ni a otra parcela.
				return InteractionResult.FAIL;
			}
			if (!(enMano.getItem() instanceof BucketItem || enMano.getItem() instanceof BoatItem || enMano.getItem() instanceof SpawnEggItem)) {
				return InteractionResult.PASS;
			}
			if (mano == InteractionHand.MAIN_HAND && coloca(enMano)) {
				avisar(j, j.blockPosition());
			}
			reenviar(j);
			return InteractionResult.FAIL;
		});
		UseEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> {
			if (nivel.isClientSide()) {
				return InteractionResult.PASS;
			}
			if (e.entityTags().contains(Lance.ETIQUETA)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp) {
					Lance.golpe(sp, e);
				}
				return InteractionResult.SUCCESS;
			}
			if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Bedrock.es(sp) && (atiende(e) || e.entityTags().contains(MesasCasino.CARRERA)) && Formularios.repetido(sp)) {
				return InteractionResult.SUCCESS;
			}
			if (e.entityTags().contains(Ivy.ETIQUETA)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp) {
					Ivy.hablar(sp);
				}
				return InteractionResult.SUCCESS;
			}
			if (e.entityTags().contains(Noria.ETIQUETA)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp) {
					Noria.subir(sp);
				}
				return InteractionResult.SUCCESS;
			}
			if (e.entityTags().contains(Suelto.ETIQUETA)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp) {
					Suelto.clicEn(sp, e, false);
				}
				return InteractionResult.SUCCESS;
			}
			Monumento obra = Estatua.de(e);
			if (obra != null) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Sesion.iniciada(sp)) {
					MenuMonedas.obra(sp, obra);
				}
				return InteractionResult.SUCCESS;
			}
			Postes.Poste poste = Postes.de(e);
			if (poste != null) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Sesion.iniciada(sp)) {
					MenuPostes.abrir(sp, poste);
				}
				return InteractionResult.SUCCESS;
			}
			if (e.entityTags().contains(MesasCasino.CARRERA)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Sesion.iniciada(sp)) {
					MenuCarrera.abrir(sp);
				}
				return InteractionResult.SUCCESS;
			}
			if (e.entityTags().contains(Campeon.ETIQUETA)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Sesion.iniciada(sp)) {
					MenuJuegos.abrir(sp);
				}
				return InteractionResult.SUCCESS;
			}
			String crono = Contrarreloj.de(e);
			if (crono != null) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Sesion.iniciada(sp)) {
					MenuContrarreloj.ver(sp, Contrarreloj.Trazado.de(crono));
				}
				return InteractionResult.SUCCESS;
			}
			if (e.entityTags().contains(Vida.VECINO)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp) {
					if (!Vecinos.pasea(e) || !Feria.broma(sp)) {
						Vecinos.hablar(sp, e);
					}
				}
				return InteractionResult.SUCCESS;
			}
			if (e.entityTags().contains(SalaFiestas.ATIENDE)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Sesion.iniciada(sp)) {
					Fiesta.hablar(sp, e.position());
				}
				return InteractionResult.SUCCESS;
			}
			if (e instanceof Player) {
				return InteractionResult.PASS;
			}
			if ((ObjetoBase.es(j.getItemInHand(mano)) || Propio.es(j.getItemInHand(mano))) && (e instanceof ItemFrame || e instanceof ArmorStand || e instanceof Allay || !BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("minecraft"))) {
				reenviar(j);
				return InteractionResult.FAIL; // Se lo quedarían.
			}
			boolean deFuera = Obra.deFuera(e);
			if (deFuera && e instanceof WanderingTrader && !Obra.activa(j) && !(j.getItemInHand(mano).getItem() instanceof NameTagItem)) {
				return InteractionResult.PASS; // El vendedor ambulante atiende a todos.
			}
			if (deFuera && ciudad(e)) {
				// Un animal o un vehículo de supervivencia que ya estaba en la parcela: su dueño puede sacarlo, pero no cargarlo de cosas creadas.
				if (Obra.activa(j)) {
					decir((ServerPlayer) j, "animales", "&fEn modo creativo solo puedes usar los animales creados aquí");
					return InteractionResult.FAIL;
				}
				int zona = Plano.zona(e.getBlockX(), e.getBlockZ());
				if (zona > 0 && Parcelas.puede(zona, j.getUUID())) {
					return InteractionResult.PASS;
				}
			}
			if (Bases.hay(nivel, e.getBlockX(), e.getBlockZ()) && (suyo(j, e) || e instanceof AbstractBoat && !(e instanceof ContainerEntity))) {
				return InteractionResult.PASS; // Quien pasa por una base sale con su caballo o en su barca.
			}
			return puede(j, nivel, e.blockPosition()) ? InteractionResult.PASS : InteractionResult.FAIL;
		});
		AttackEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> {
			if (nivel.isClientSide()) {
				return InteractionResult.PASS;
			}
			if (e.entityTags().contains(Lance.ETIQUETA)) {
				if (j instanceof ServerPlayer sp) {
					Lance.golpe(sp, e);
				}
				return InteractionResult.FAIL;
			}
			if (e instanceof Fiera.Bulto c) {
				j.attack(c.de);
				return InteractionResult.FAIL;
			}
			if (golpea(j) && atiende(e)) {
				UseEntityCallback.EVENT.invoker().interact(j, nivel, InteractionHand.MAIN_HAND, e, golpe);
				return InteractionResult.FAIL;
			}
			if (e.entityTags().contains(Suelto.ETIQUETA) && j instanceof ServerPlayer sp) {
				Suelto.clicEn(sp, e, true);
				return InteractionResult.FAIL;
			}
			if (e.entityTags().contains(Vida.VECINO) && j instanceof ServerPlayer sp) {
				Vecinos.golpear(sp, e);
				return InteractionResult.FAIL;
			}
			if (e.entityTags().contains(Ivy.ETIQUETA) || e.entityTags().contains(Vida.ETIQUETA) && !Vida.sePelea(e)) {
				return InteractionResult.FAIL;
			}
			return e instanceof Player || puedeGolpear(j, e) ? InteractionResult.PASS : InteractionResult.FAIL;
		});
		// El fuego que quedó encendido de antes: se le vuelve a dar su turno, y FireBlockMixin decide si se queda.
		ServerChunkEvents.CHUNK_LOAD.register((nivel, chunk, nuevo) -> {
			if (!nuevo && ciudad(nivel, chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ())) {
				chunk.findBlocks(b -> b.is(Blocks.FIRE), (p, b) -> nivel.scheduleTick(p.immutable(), Blocks.FIRE, 40));
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victima, fuente, dano) -> permiteDano(victima, fuente));
	}

	private static InteractionResult usar(Player j, Level nivel, InteractionHand mano, BlockHitResult golpe) {
		if (nivel.isClientSide()) {
			return InteractionResult.PASS;
		}
		if (sinVetados(j, mano)) {
			return InteractionResult.FAIL;
		}
		if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Bedrock.es(sp) && !libre(j) && (atiende(sp, golpe.getBlockPos()) || PiezaBase.es(nivel.getBlockState(golpe.getBlockPos())) || Expositor.es(nivel.getBlockState(golpe.getBlockPos()))) && Formularios.repetido(sp)) {
			return InteractionResult.SUCCESS;
		}
		if (j instanceof ServerPlayer sp && (PiezaBase.usar(sp, mano, golpe) || Miniaturas.usar(sp, mano, golpe) || Expositor.usar(sp, mano, golpe) || Muestrario.usar(sp, mano, golpe))) {
			reenviar(j);
			return InteractionResult.SUCCESS;
		}
		BlockPos pos = golpe.getBlockPos();
		if (nivel.dimension() == Level.OVERWORLD && Calvomatica.es(pos) && !j.isShiftKeyDown() && j instanceof ServerPlayer sp && !puede(j, nivel, pos)) {
			if (mano == InteractionHand.MAIN_HAND) {
				Calvomatica.abrir(sp);
			}
			return InteractionResult.SUCCESS;
		}
		if (!libre(j) && mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp && Feria.tocaAnte(sp, nivel.getBlockState(pos))) {
			return InteractionResult.SUCCESS;
		}
		if (!libre(j) && j instanceof ServerPlayer sp && Instrumentos.tocado(sp, golpe, mano == InteractionHand.MAIN_HAND)) {
			return InteractionResult.SUCCESS;
		}
		if (nivel.dimension() == Level.OVERWORLD && !libre(j) && j instanceof ServerPlayer sp && Mostrador.en(pos) instanceof String puesto) {
			if (mano == InteractionHand.MAIN_HAND && !Trompeta.mostrador(sp, puesto)) {
				Mostrador.abrir(sp, puesto);
			}
			return InteractionResult.SUCCESS;
		}
		if (nivel.dimension() == Level.OVERWORLD && !libre(j) && j instanceof ServerPlayer sp && Postes.en(pos) instanceof Postes.Poste poste) {
			if (mano == InteractionHand.MAIN_HAND && Sesion.iniciada(sp)) {
				MenuPostes.abrir(sp, poste);
			}
			return InteractionResult.SUCCESS;
		}
		if (nivel.dimension() == Level.OVERWORLD && !libre(j) && j instanceof ServerPlayer sp && Suerte.en(pos) instanceof Consumer<ServerPlayer> suerte) {
			if (mano == InteractionHand.MAIN_HAND && Sesion.iniciada(sp)) {
				Recreativa.toca(sp, golpe.getLocation());
				suerte.accept(sp);
			}
			return InteractionResult.SUCCESS;
		}
		if (nivel.dimension() == Level.OVERWORLD && !libre(j) && j instanceof ServerPlayer sp && Fiesta.en(pos) instanceof Consumer<ServerPlayer> fiesta) {
			if (mano == InteractionHand.MAIN_HAND && Sesion.iniciada(sp)) {
				fiesta.accept(sp);
			}
			return InteractionResult.SUCCESS;
		}
		if (nivel.dimension() == Level.OVERWORLD && !libre(j) && j instanceof ServerPlayer sp && Servicios.en(pos) instanceof String orden) {
			if (mano == InteractionHand.MAIN_HAND && Sesion.iniciada(sp)) {
				Servicios.usar(sp, orden);
			}
			return InteractionResult.SUCCESS;
		}
		Plano.Parcela delBaul = nivel.dimension() == Level.OVERWORLD ? BaulMorado.en(pos) : null;
		if (delBaul != null && j instanceof ServerPlayer sp && !libre(j)) {
			if (mano == InteractionHand.MAIN_HAND) {
				Obra.alternar(sp, delBaul);
			}
			return InteractionResult.SUCCESS;
		}
		if (Obra.activa(j) && nivel.getBlockState(pos).is(Blocks.ENDER_CHEST)) {
			// Es el mismo en todas partes: por ahí saldría lo creado.
			Obra.impide((ServerPlayer) j);
			return InteractionResult.FAIL;
		}
		BlockPos vecino = pos.relative(golpe.getDirection());
		if (decoracion(j.getItemInHand(mano).getItem()) && franja(j, vecino, mano == InteractionHand.MAIN_HAND)) {
			return InteractionResult.FAIL; // Los bloques, en BlockItemMixin.
		}
		BlockState tocado = nivel.getBlockState(pos);
		if (transforma(j.getItemInHand(mano)) && !tocado.hasBlockEntity() && !deVisita(tocado) && enFranja(j, pos)) {
			reenviar(j);
			return InteractionResult.FAIL;
		}
		boolean base = Bases.hay(nivel, pos.getX(), pos.getZ()) && !Bases.comun(nivel, pos);
		if (base && tumba(tocado)) {
			return InteractionResult.PASS; // Cada uno recoge la suya, muera donde muera.
		}
		if (base && Pirateo.usar((ServerPlayer) j, mano, golpe) instanceof InteractionResult hecho) {
			return hecho;
		}
		boolean dentro = puede(j, nivel, pos);
		if (!dentro && guarda(nivel.getBlockState(pos)) && Parcelas.puede(Plano.zona(pos.getX(), pos.getZ()), j.getUUID())) {
			decir((ServerPlayer) j, "cofre", "&fEste cofre es decorativo. Usa el baúl de la ciudad: &e/baul");
			reenviar(j);
			return InteractionResult.FAIL;
		}
		if (dentro && j.getItemInHand(mano).getItem() instanceof MinecartItem && deVisitaEnMazmorra(j, pos)) {
			reenviar(j);
			return InteractionResult.FAIL;
		}
		// Poner un bloque en el borde de tu parcela no debe colocarlo en la acera.
		if (dentro && puede(j, nivel, vecino)) {
			return InteractionResult.PASS;
		}
		ItemStack enMano = j.getItemInHand(mano);
		boolean soloAbrir = enMano.isEmpty() || !j.isShiftKeyDown();
		if (soloAbrir && !(base && !dentro) && deVisita(nivel.getBlockState(pos))) {
			if (enMano.isEmpty()) {
				return InteractionResult.PASS;
			}
			// De visita se usa el bloque, no lo que se lleva en la mano.
			if (nivel.getBlockState(pos).useWithoutItem(nivel, j, golpe).consumesAction()) {
				return InteractionResult.SUCCESS;
			}
		}
		if (dentro && enMano.isEmpty()) {
			return InteractionResult.PASS;
		}
		if (j instanceof ServerPlayer sp && Feria.usaAnte(sp, mano)) {
			return InteractionResult.SUCCESS;
		}
		if (enMano.has(DataComponents.CONSUMABLE)) {
			// Comer mirando al suelo de la ciudad.
			return mano == InteractionHand.MAIN_HAND ? comer(j, nivel, mano) : InteractionResult.FAIL;
		}
		if (base && !dentro && seUsa(tocado)) {
			decir((ServerPlayer) j, "base", Torretas.deQuien(Bases.en(nivel, pos.getX(), pos.getZ())));
		} else if (ibaAColocar(j, mano, golpe, tocado)) {
			avisar(j, dentro ? vecino : pos);
		}
		reenviar(j);
		return InteractionResult.FAIL;
	}

	/** Lo que se cuelga o se pone de pie sin ser un bloque, muebles incluidos. */
	private static boolean decoracion(Item i) {
		return i instanceof HangingEntityItem || i instanceof ArmorStandItem || i instanceof CushionItem || DE_PIE.contains(i.getClass().getName()) || i.getClass().getName().startsWith("de.tomalbrc.filament.decoration");
	}

	private static boolean mirando(Player j, Level nivel) {
		Vec3 ojos = j.getEyePosition();
		Vec3 fin = ojos.add(j.getViewVector(1.0F).scale(j.blockInteractionRange() + 1));
		// Según el objeto, el agua se atraviesa o no: tiene que valer de todas las maneras.
		for (ClipContext.Fluid agua : MIRADAS) {
			BlockPos p = BlockPos.containing(nivel.clip(new ClipContext(ojos, fin, ClipContext.Block.OUTLINE, agua, j)).getLocation());
			if (!puede(j, nivel, p)) {
				return false;
			}
			for (Direction d : Direction.Plane.HORIZONTAL) {
				if (!puede(j, nivel, p.relative(d))) {
					return false;
				}
			}
		}
		return true;
	}

	/** Lo que no se admite en modo creativo tampoco se usa. */
	private static boolean sinVetados(Player j, InteractionHand mano) {
		if (!Obra.activa(j) || !Obra.vetado(j.getItemInHand(mano))) {
			return false;
		}
		j.setItemInHand(mano, ItemStack.EMPTY);
		reenviar(j);
		return true;
	}

	private static InteractionResult comer(Player j, Level nivel, InteractionHand mano) {
		return j.getItemInHand(mano).use(nivel, j, mano);
	}

	/** El cliente ya ha pintado el bloque que no se le ha dejado poner: se le devuelve su inventario real. */
	private static void reenviar(Player j) {
		if (j instanceof ServerPlayer sp) {
			sp.containerMenu.sendAllDataToRemote();
		}
	}

	private static boolean permiteDano(LivingEntity victima, DamageSource fuente) {
		// En la sala de espera nadie muere, porque su tumba quedaría allí: ni quien se desconectó mientras caía ni quien lo hizo ya muerto, a quien EasyAuth mata otra vez al identificarse.
		if (victima.level().dimension() == CalvosCraft.LIMBO) {
			return false;
		}
		if (fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return true;
		}
		if (victima.level().dimension() == Juegos.MUNDO) {
			return Juegos.permiteDano(victima, fuente);
		}
		Entity autor = fuente.getEntity();
		boolean victimaDentro = ciudad(victima);
		if (victima instanceof ServerPlayer) {
			if (autor instanceof Player && autor != victima && (victimaDentro || ciudad(autor))) {
				if (autor instanceof ServerPlayer sp) {
					decir(sp, "pvp", "&cEn la ciudad no hay PvP. Solo se puede combatir fuera de la muralla.");
				}
				return false;
			}
			// Dentro de la muralla no se sufre ningún daño: nada de trampas para quedarse con lo de otro.
			return !victimaDentro;
		}
		if (!victimaDentro) {
			if (Bases.hay(victima.level(), victima.getBlockX(), victima.getBlockZ()) && !salvaje(victima)) {
				Entity causa = autor instanceof OwnableEntity mascota && mascota.getOwner() instanceof Player amo ? amo : autor;
				// Las flechas de un dispensador no tienen autor, y pueden venir de fuera.
				return !fuente.is(DamageTypeTags.IS_EXPLOSION) && !(autor == null && fuente.getDirectEntity() instanceof Projectile) && !(causa instanceof Player j && !puedeGolpear(j, victima));
			}
			return true;
		}
		// Lo que hace un lobo o un gato es cosa de su dueño.
		if ((autor instanceof OwnableEntity mascota && mascota.getOwner() instanceof Player amo ? amo : autor) instanceof Player j) {
			return puedeGolpear(j, victima);
		}
		Vec3 desde = fuente.getSourcePosition();
		return desde == null || Plano.zona(Mth.floor(desde.x), Mth.floor(desde.z)) == Plano.zona(victima.getBlockX(), victima.getBlockZ());
	}
}
