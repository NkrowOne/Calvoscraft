package gg.calvos.craft.juego;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.Modpack;
import gg.calvos.craft.ciudad.Boceto;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/**
 * Una línea en el chat para quien se está perdiendo algo, justo cuando lo tiene cerca: los locales amueblados y la noria.
 * Como mucho una vez por semana, nunca nada más entrar y nunca a la vez que otra cosa.
 */
public final class Vistas {
	private static final int CADA = 20;
	/** Un minuto en el mundo antes de decir nada. */
	private static final int CALMA = 1200;
	private static final int SEMANA = 7;
	private static final int CERCA = 3;

	private record Sitio(double x0, double z0, double x1, double z1) {
		boolean cerca(ServerPlayer j) {
			return j.getX() > this.x0 - CERCA && j.getX() < this.x1 + CERCA && j.getZ() > this.z0 - CERCA && j.getZ() < this.z1 + CERCA;
		}
	}

	private static final List<Sitio> SITIOS = sitios();

	private Vistas() {
	}

	private static List<Sitio> sitios() {
		List<Sitio> l = new ArrayList<>();
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("edificios")) {
			JsonObject o = e.getAsJsonObject();
			l.add(new Sitio(o.get("x0").getAsDouble(), o.get("z0").getAsDouble(), o.get("x1").getAsDouble() + 1, o.get("z1").getAsDouble() + 1));
		}
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("norias")) {
			JsonObject o = e.getAsJsonObject();
			double x = o.get("x").getAsDouble(), z = o.get("z").getAsDouble(), r = o.get("r").getAsDouble();
			l.add(new Sitio(x - r, z - 5, x + r, z + 5));
		}
		return List.copyOf(l);
	}

	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (j.tickCount > CALMA && j.level().dimension() == Level.OVERWORLD && Sesion.iniciada(j) && !Bienvenida.ocupada(j) && !Combate.enCombate(j)
				&& SITIOS.stream().anyMatch(s -> s.cerca(j))) {
				avisar(j);
			}
		}
	}

	private static void avisar(ServerPlayer j) {
		if (Modpack.de(j) != Modpack.Estado.NO_PUEDE) {
			// En Java los gráficos son obligatorios y los muebles se ven bien; si no lleva el modpack, vale el recordatorio de siempre, con su mismo límite.
			Bienvenida.recordarModpack(j);
		} else if (Economia.hoy() - Parcelas.cuenta(j.getUUID()).diaVistas >= SEMANA) {
			Parcelas.cambiar(j.getUUID(), c -> c.diaVistas = Economia.hoy());
			j.sendSystemMessage(Texto.aviso("&fEsta es una versión sencilla de la ciudad. En &bMinecraft Java &fse muestran los muebles y la noria completos: &bminecraft.calvos.gg"));
		}
	}
}
