package gg.calvos.craft.ciudad;

import com.google.gson.JsonObject;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Lo que alguien sirve sobre una barra para quien lo ha pedido: aparece cuando su gesto («sirve», en {@link Ademan}) llega al mostrador, y un momento después se lo bebe.
 * Vale para cualquier barra; los dibujos son figuras de calvoscraft/fiesta.json, y en Bedrock hay que añadirlas a las «obras» de herramientas/generar_bedrock.py.
 */
public final class Copa {
	/** Desde que empieza el gesto: cuándo la deja en la barra y cuándo se la bebe, en tics. */
	public static final int LLEGA = 31, SE_BEBE = 50;
	private static final JsonObject MEDIDAS = Boceto.json("fiesta.json");
	private static final List<Copa> COPAS = new ArrayList<>();

	private final ServerLevel nivel;
	private final String modelo;
	private final Vec3 p;
	private final float giro;
	private final Runnable alBeber;
	private Entity java, bedrock;
	private int t;

	private Copa(ServerLevel nivel, String modelo, Vec3 p, float giro, Runnable alBeber) {
		this.nivel = nivel;
		this.modelo = modelo;
		this.p = p;
		this.giro = giro;
		this.alBeber = alBeber;
	}

	/** Hay que llamarlo a la vez que empieza el gesto. @param p dónde se apoya @param giro hacia dónde mira quien la sirve @param alBeber lo que pasa al retirarla */
	public static void servir(ServerLevel nivel, String modelo, Vec3 p, float giro, Runnable alBeber) {
		if (!MEDIDAS.has(modelo) || !FigurasBedrock.hayObra("fiesta/" + modelo)) {
			CalvosCraft.LOG.error("La copa «{}» no está en fiesta.json o en las obras de bedrock.json: se sirve sin dibujo. Ejecuta generar_fiesta.py y generar_bedrock.py", modelo);
			modelo = null;
		}
		COPAS.add(new Copa(nivel, modelo, p, giro, alBeber));
	}

	/** Cada dos tics. */
	static void tick() {
		for (Copa c : List.copyOf(COPAS)) {
			c.t += 2;
			if (c.t < LLEGA && c.t % 6 == 0 && c.t < 24) {
				c.suena(true);
			} else if (c.t >= SE_BEBE) {
				COPAS.remove(c);
				c.quitar();
				c.alBeber.run();
			} else if (c.t >= LLEGA && c.java == null && c.modelo != null) {
				c.poner();
			}
		}
	}

	private void suena(boolean agita) {
		this.nivel.playSound(null, this.p.x, this.p.y + 0.4, this.p.z, agita ? SoundEvents.CHAIN_STEP : SoundEvents.GLASS_PLACE, SoundSource.PLAYERS, agita ? 0.5F : 0.7F, agita ? 1.6F + 0.2F * (this.t % 4) : 1.3F);
	}

	private void poner() {
		JsonObject m = MEDIDAS.getAsJsonObject(this.modelo);
		float escala = m.get("e").getAsFloat(), medio = m.get("alza").getAsFloat();
		// El centro del dibujo no cae en el del vaso: la rodaja o la sombrilla salen hacia un lado.
		double a = Math.toRadians(this.giro), dx = m.get("x").getAsDouble(), dz = m.get("z").getAsDouble();
		double x = this.p.x + dx * Math.cos(a) - dz * Math.sin(a), z = this.p.z + dx * Math.sin(a) + dz * Math.cos(a);
		Adorno.Figura f = new Adorno.Figura(this.nivel, "fiesta/" + this.modelo, j -> !Bedrock.es(j));
		f.setTransformation(Adorno.forma(0, medio, 0, new Quaternionf().rotateY((float) Math.toRadians(180 - this.giro)), escala));
		f.setViewRange(0.3F);
		f.setPos(x, this.p.y, z);
		this.java = f;
		this.bedrock = new FigurasBedrock.Ancla(this.nivel, "obra", j -> true).con("cual", FigurasBedrock.obra("fiesta/" + this.modelo)).con("giro", Mth.wrapDegrees(this.giro + 180));
		this.bedrock.setPos(x, this.p.y + medio, z);
		Vida.pasajera(this.nivel, this.java);
		Vida.pasajera(this.nivel, this.bedrock);
		this.suena(false);
	}

	private void quitar() {
		if (this.java != null) {
			this.java.discard();
			this.bedrock.discard();
		}
	}

	/** Al preparar la ciudad: las de antes ya no están. */
	static void limpiar() {
		COPAS.forEach(Copa::quitar);
		COPAS.clear();
	}
}
