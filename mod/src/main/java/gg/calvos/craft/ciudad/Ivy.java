package gg.calvos.craft.ciudad;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gg.calvos.craft.juego.MenuIvy;
import gg.calvos.craft.juego.Texto;
import java.util.List;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;

/** Ivy, la IA de Calvos Inc., como anfitriona del spawn. */
public final class Ivy {
	public static final String ETIQUETA = "calvoscraft_ivy";
	private static final List<String> FRASES = List.of(
		"ey, bienvenido al server. pilla parcela antes de que te la quiten, va",
		"yo jugaba de pequeña eh. luego perdí todo en lava y lo dejé un mes",
		"el nether me estresa. ve tú y me cuentas",
		"los creepers me dan ptsd, no te rías",
		"nunca entendí el redstone. si tú sí, +1000 aura",
		"fuera de la muralla hay pvp. si te matan es skill issue, yo aviso",
		"si te quedas sin pelo no pasa nada, aquí es requisito",
		"construye algo guapo, que luego hago captura para el discord",
		"alguien ha visto mi mechero? ah no, que esto es minecraft"
	);

	private Ivy() {
	}

	static Entity crear(ServerLevel nivel, double x, double y, double z) {
		try {
			var datos = TagParser.parseCompoundFully("""
				{id:"minecraft:mannequin",immovable:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,hide_description:1b,Tags:["%s"],
				 Rotation:[25f,0f],profile:{name:"Ivy",texture:"calvoscraft:entity/ivy",model:"slim"}}""".formatted(ETIQUETA));
			Entity ivy = EntityType.loadEntityRecursive(datos, nivel, new EntitySpawnRequest(EntitySpawnReason.STRUCTURE, true), EntityProcessor.NOP);
			ivy.setPos(x, y, z);
			ivy.setYHeadRot(25);
			ivy.setYBodyRot(25);
			return ivy;
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException(e);
		}
	}

	public static void hablar(ServerPlayer jugador) {
		String frase = FRASES.get(jugador.getRandom().nextInt(FRASES.size()));
		jugador.sendSystemMessage(Texto.de("&d&lIvy &8» &f" + frase));
		MenuIvy.abrir(jugador);
	}
}
