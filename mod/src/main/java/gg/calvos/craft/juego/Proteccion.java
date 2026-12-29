package gg.calvos.craft.juego;

import gg.calvos.craft.ciudad.Ivy;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.ciudad.Vida;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Dentro de la muralla solo se toca lo propio y nadie hace daño a nadie. */
public final class Proteccion {
	private Proteccion() {
	}

	public static boolean ciudad(Level nivel, int x, int z) {
		return nivel.dimension() == Level.OVERWORLD && Plano.enCiudad(x, z);
	}

	public static boolean ciudad(Entity e) {
		return ciudad(e.level(), e.getBlockX(), e.getBlockZ());
	}

	/** Los administradores en creativo construyen en cualquier sitio; en supervivencia son uno más. */
	static boolean libre(Player j) {
		return j.isCreative() && j instanceof ServerPlayer sp && sp.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static boolean puede(Player j, Level nivel, int x, int z) {
		if (!ciudad(nivel, x, z) || libre(j)) {
			return true;
		}
		int zona = Plano.zona(x, z);
		return zona > 0 && Parcelas.puede(zona, j.getUUID());
	}

	private static boolean puede(Player j, Level nivel, BlockPos p) {
		return puede(j, nivel, p.getX(), p.getZ());
	}

	/** Criaturas y proyectiles: los de un jugador pueden lo que él; los demás, solo dentro de su misma parcela y sin ser monstruos. */
	public static boolean puedeRomper(Entity quien, Level nivel, BlockPos p) {
		if (!ciudad(nivel, p.getX(), p.getZ())) {
			return true;
		}
		Entity autor = quien instanceof Projectile proyectil && proyectil.getOwner() != null ? proyectil.getOwner() : quien;
		if (autor instanceof Player j) {
			return puede(j, nivel, p);
		}
		int zona = Plano.zona(p.getX(), p.getZ());
		return zona > 0 && zona == Plano.zona(autor.getBlockX(), autor.getBlockZ()) && !(autor instanceof Enemy) && !(autor instanceof Projectile);
	}

	private static void avisar(Player j, BlockPos p) {
		if (!(j instanceof ServerPlayer sp)) {
			return;
		}
		int zona = Plano.zona(p.getX(), p.getZ());
		Parcelas.Titulo t = zona > 0 ? Parcelas.titulo(zona) : null;
		String pega = zona > 0 && t == null ? Parcelas.pega(j.getUUID(), Plano.PARCELAS.get(zona - 1)) : null;
		sp.sendSystemMessage(
			Texto.de(
				zona <= 0 ? "&fEsta zona es común y no se puede modificar. Construye en &e/parcela"
					: t != null ? "&fParcela de &6" + Parcelas.nombre(t.dueno) + "&f. Pídele que te añada como amigo."
					: pega != null ? pega : "&aParcela libre. &fHaz clic en su cartel para reclamarla."
			),
			true
		);
	}

	/** Cosas que cualquiera puede usar de visita: puertas, botones y puestos de trabajo que no guardan nada. */
	private static boolean deVisita(BlockState b) {
		return b.is(BlockTags.WOODEN_DOORS) || b.is(BlockTags.FENCE_GATES) || b.is(BlockTags.WOODEN_TRAPDOORS) || b.is(BlockTags.BUTTONS)
			|| b.is(Blocks.CRAFTING_TABLE) || b.is(Blocks.ENDER_CHEST) || b.is(Blocks.BELL);
	}

	public static void registrar() {
		PlayerBlockBreakEvents.BEFORE.register((nivel, j, pos, estado, be) -> {
			boolean ok = puede(j, nivel, pos);
			if (!ok) {
				avisar(j, pos);
			}
			return ok;
		});
		AttackBlockCallback.EVENT.register((j, nivel, mano, pos, cara) -> {
			if (nivel.isClientSide() || puede(j, nivel, pos)) {
				return InteractionResult.PASS;
			}
			avisar(j, pos);
			return InteractionResult.FAIL;
		});
		UseBlockCallback.EVENT.register((j, nivel, mano, golpe) -> {
			if (nivel.isClientSide()) {
				return InteractionResult.PASS;
			}
			BlockPos pos = golpe.getBlockPos();
			if (nivel.dimension() == Level.OVERWORLD && Calvomatica.es(pos) && !j.isShiftKeyDown() && j instanceof ServerPlayer sp && !puede(j, nivel, pos)) {
				if (mano == InteractionHand.MAIN_HAND) {
					Calvomatica.abrir(sp);
				}
				return InteractionResult.SUCCESS;
			}
			if (nivel.dimension() == Level.OVERWORLD && Mercado.es(pos) && !j.isCreative() && j instanceof ServerPlayer sp) {
				if (mano == InteractionHand.MAIN_HAND) {
					Mercado.abrir(sp);
				}
				return InteractionResult.SUCCESS;
			}
			Plano.Parcela delCartel = nivel.dimension() == Level.OVERWORLD ? Carteles.en(pos) : null;
			if (delCartel != null && j instanceof ServerPlayer sp && !j.isCreative()) {
				if (mano == InteractionHand.MAIN_HAND) {
					Ventanas.cartel(sp, delCartel);
				}
				return InteractionResult.SUCCESS;
			}
			BlockPos vecino = pos.relative(golpe.getDirection());
			boolean dentro = puede(j, nivel, pos);
			// Poner un bloque en el borde de tu parcela no debe colocarlo en la acera.
			if (dentro && puede(j, nivel, vecino)) {
				return InteractionResult.PASS;
			}
			ItemStack enMano = j.getItemInHand(mano);
			boolean soloAbrir = enMano.isEmpty() || !j.isShiftKeyDown();
			if (soloAbrir && deVisita(nivel.getBlockState(pos))) {
				return InteractionResult.PASS;
			}
			if (dentro && enMano.isEmpty()) {
				return InteractionResult.PASS;
			}
			if (enMano.has(DataComponents.CONSUMABLE)) {
				// Comer mirando al suelo de la ciudad.
				return mano == InteractionHand.MAIN_HAND ? comer(j, nivel, mano) : InteractionResult.FAIL;
			}
			avisar(j, dentro ? vecino : pos);
			reenviar(j);
			return InteractionResult.FAIL;
		});
		UseItemCallback.EVENT.register((j, nivel, mano) -> {
			// Cubos, barcas y huevos se colocan sin pasar por UseBlock.
			if (nivel.isClientSide() || puede(j, nivel, j.blockPosition()) && mirando(j, nivel)) {
				return InteractionResult.PASS;
			}
			ItemStack enMano = j.getItemInHand(mano);
			boolean coloca = enMano.getItem() instanceof net.minecraft.world.item.BucketItem
				|| enMano.getItem() instanceof net.minecraft.world.item.BoatItem
				|| enMano.getItem() instanceof net.minecraft.world.item.SpawnEggItem;
			if (!coloca) {
				return InteractionResult.PASS;
			}
			avisar(j, j.blockPosition());
			reenviar(j);
			return InteractionResult.FAIL;
		});
		UseEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> {
			if (nivel.isClientSide()) {
				return InteractionResult.PASS;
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
			if (e.entityTags().contains(Vida.VECINO)) {
				if (mano == InteractionHand.MAIN_HAND && j instanceof ServerPlayer sp) {
					Vecinos.hablar(sp, e);
				}
				return InteractionResult.SUCCESS;
			}
			if (e instanceof Player || puede(j, nivel, e.blockPosition())) {
				return InteractionResult.PASS;
			}
			avisar(j, e.blockPosition());
			return InteractionResult.FAIL;
		});
		AttackEntityCallback.EVENT.register((j, nivel, mano, e, golpe) -> {
			if (nivel.isClientSide()) {
				return InteractionResult.PASS;
			}
			if (e.entityTags().contains(Ivy.ETIQUETA) || e.entityTags().contains(Vida.ETIQUETA)) {
				return InteractionResult.FAIL;
			}
			return e instanceof Player || puede(j, nivel, e.blockPosition()) ? InteractionResult.PASS : InteractionResult.FAIL;
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victima, fuente, dano) -> permiteDano(victima, fuente));
	}

	private static boolean mirando(Player j, Level nivel) {
		var golpe = j.pick(j.blockInteractionRange() + 1, 1.0F, true);
		BlockPos p = BlockPos.containing(golpe.getLocation());
		for (Direction d : Direction.Plane.HORIZONTAL) {
			if (!puede(j, nivel, p.relative(d))) {
				return false;
			}
		}
		return puede(j, nivel, p);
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
		if (fuente.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return true;
		}
		Entity autor = fuente.getEntity();
		boolean victimaDentro = ciudad(victima);
		if (victima instanceof ServerPlayer) {
			if (autor instanceof Player && autor != victima && (victimaDentro || ciudad(autor))) {
				if (autor instanceof ServerPlayer sp) {
					sp.sendSystemMessage(Texto.de("&cEn la ciudad no hay PvP. Solo se puede combatir fuera de la muralla."), true);
				}
				return false;
			}
			// En la calle y de visita no se sufre ningún daño: nada de trampas para quedarse con lo de otro. En lo propio se vive en supervivencia normal.
			int zona = Plano.zona(victima.getBlockX(), victima.getBlockZ());
			return !victimaDentro || zona > 0 && Parcelas.puede(zona, victima.getUUID());
		}
		if (!victimaDentro) {
			return true;
		}
		Entity directa = fuente.getDirectEntity();
		boolean deAlLado = directa != null && Plano.zona(directa.getBlockX(), directa.getBlockZ()) != Plano.zona(victima.getBlockX(), victima.getBlockZ());
		return autor instanceof Player j ? puede(j, victima.level(), victima.blockPosition()) : !deAlLado;
	}
}
