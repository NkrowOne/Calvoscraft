package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Constructor;
import gg.calvos.craft.ciudad.Plano;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Sala de espera de quien aún no ha iniciado sesión, y recibimiento de quien ya está dentro. */
public final class Bienvenida {
	private static final Set<UUID> RECIBIDOS = new HashSet<>();

	private Bienvenida() {
	}

	public static void crearLimbo(MinecraftServer servidor) {
		ServerLevel limbo = servidor.getLevel(CalvosCraft.LIMBO);
		if (limbo == null) {
			CalvosCraft.LOG.error("Falta la dimensión calvoscraft:limbo");
			return;
		}
		for (BlockPos p : BlockPos.betweenClosed(-4, 64, -4, 4, 70, 4)) {
			int lado = Math.max(Math.abs(p.getX()), Math.abs(p.getZ()));
			String b = p.getY() == 64
				? lado == 0 ? "sea_lantern" : lado == 1 ? "chiseled_polished_blackstone" : lado == 4 ? "gold_block" : "polished_blackstone_bricks"
				: lado == 4 || p.getY() == 70 ? "barrier" : "air";
			limbo.setBlock(p, Constructor.bloque(b), 2);
		}
	}

	/** Se comprueba cada segundo: EasyAuth saca del limbo cuando el jugador ya está identificado. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % 20 != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (Sesion.iniciada(j) && j.level().dimension() != CalvosCraft.LIMBO && RECIBIDOS.add(j.getUUID())) {
				recibir(j);
			}
		}
	}

	public static void salir(ServerPlayer j) {
		if (RECIBIDOS.remove(j.getUUID())) {
			Discord.ivy("🔴 **" + j.getGameProfile().name() + "** se ha ido");
		}
	}

	public static void alSpawn(ServerPlayer j) {
		ServerLevel nivel = CalvosCraft.servidor().overworld();
		BlockPos s = Plano.SPAWN;
		j.teleportTo(nivel, s.getX() + 0.5, s.getY(), s.getZ() + 0.5, Set.<Relative>of(), 180, -8, true);
	}

	private static void recibir(ServerPlayer j) {
		String nombre = j.getGameProfile().name();
		Parcelas.recordar(j.getUUID(), nombre);
		boolean nuevo = Parcelas.estrenarKit(j.getUUID());
		j.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
		j.connection.send(new ClientboundSetSubtitleTextPacket(Texto.de(nuevo ? "&fBienvenido al servidor de &b&lCalvos Inc." : "&fOtra vez por aquí, &e" + nombre)));
		j.connection.send(new ClientboundSetTitleTextPacket(Component.literal(Texto.LOGO)));
		// Señal que entiende Xaero's Minimap: sin radar de jugadores, que con PvP sería hacer trampa.
		j.sendSystemMessage(Component.literal("§f§a§i§r§x§a§e§r§o"));
		if (nuevo) {
			alSpawn(j);
			for (ItemStack i : new ItemStack[] {
				new ItemStack(Items.STONE_SWORD), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE),
				new ItemStack(Items.BREAD, 16), new ItemStack(Items.TORCH, 16)
			}) {
				j.getInventory().add(i);
			}
			j.sendSystemMessage(Texto.aviso("&eTe he dejado herramientas y pan. Lo primero, tu terreno:"));
			j.sendSystemMessage(Texto.boton("  &a&l[ CONSEGUIR MI PARCELA ]", "/parcela", "&7Gratis y protegida"));
		}
		j.sendSystemMessage(
			Texto.boton("  &e[Ayuda] ", "/ayuda", "&7Todos los comandos")
				.append(Texto.enlace("&9[Discord] ", CalvosEnlaces.DISCORD))
				.append(Texto.enlace("&b[Web]", CalvosEnlaces.WEB))
		);
		Discord.ivy((nuevo ? "🆕 **" + nombre + "** ha entrado por primera vez. Un calvo más" : "🟢 **" + nombre + "** ha entrado"));
	}
}
