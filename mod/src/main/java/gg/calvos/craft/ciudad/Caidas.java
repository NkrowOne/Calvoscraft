package gg.calvos.craft.ciudad;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Lo que cae en las pruebas de las misiones (Lance.java) y las marcas del suelo. Solo lo ve quien juega.
 * Nada de aros: parece que haya que atravesarlos. Donde hay que ponerse se pinta un cuadrado, como una zona de entrega; donde hay peligro, un estallido.
 * Los modelos los esculpe herramientas/esculpir_pruebas.py. Quien juega en Java sin los gráficos del servidor ve lo mismo hecho con bloques.
 */
public final class Caidas {
	private static final Brightness DIA = new Brightness(13, 15);
	private static final int ORO = 0xFFC93C, ROJO = 0xFF4838;
	/** Lo que mide la caja, y a qué altura del suelo se pintan la sombra y la marca: así no parpadean. */
	private static final float CAJA = 1.15F;
	private static final double SOMBRA = 0.06, MARCA = 0.12;
	private static final String PIEZA = "juego/prueba_";

	private Caidas() {
	}

	/** Lo que se ve de una misma cosa: varias piezas que se mueven y se quitan a la vez. */
	private abstract static class Conjunto {
		final ServerPlayer j;
		final ServerLevel nivel;
		final boolean bedrock, graficos;
		private final List<Entity> piezas = new ArrayList<>();
		private final List<Vec3> sitios = new ArrayList<>();
		Vec3 pie;

		Conjunto(ServerPlayer j, Vec3 pie) {
			this.j = j;
			this.nivel = (ServerLevel) j.level();
			this.pie = pie;
			this.bedrock = Adorno.esBedrock(j);
			this.graficos = Adorno.conGraficos(j);
		}

		private <T extends Entity> T guarda(T e, double sube) {
			this.piezas.add(e);
			this.sitios.add(new Vec3(0, sube, 0));
			return e;
		}

		/** Una escultura, con el centro a esa altura del pie. */
		final Display figura(String modelo, double sube, float giro, float escala) {
			Adorno.Figura f = new Adorno.Figura(this.nivel, PIEZA + modelo, q -> q == this.j);
			f.mover(Adorno.forma(0, 0, 0, new Quaternionf().rotateY((float) Math.toRadians(-giro)), escala), 0);
			return this.suelta(f, sube);
		}

		final FigurasBedrock.Ancla obra(String modelo, double sube, float giro) {
			FigurasBedrock.Ancla a = new FigurasBedrock.Ancla(this.nivel, "obra", q -> q == this.j).con("cual", FigurasBedrock.obra(PIEZA + modelo)).con("giro", giro);
			return this.guarda(a.poner(this.pie.x, this.pie.y + sube, this.pie.z), sube);
		}

		final Bloque bloque(BlockState b, double sube, Transformation forma) {
			Bloque d = new Bloque(this.nivel, b, this.j);
			d.setTransformation(forma);
			return this.suelta(d, sube);
		}

		private <T extends Display> T suelta(T d, double sube) {
			d.setBrightnessOverride(DIA);
			d.setViewRange(4);
			d.setPosRotInterpolationDuration(2);
			d.setPos(this.pie.add(0, sube, 0));
			Vida.pasajera(this.nivel, d);
			return this.guarda(d, sube);
		}

		public final void mover(Vec3 a) {
			this.pie = a;
			for (int i = 0; i < this.piezas.size(); i++) {
				Vec3 p = a.add(this.sitios.get(i));
				if (this.piezas.get(i) instanceof FigurasBedrock.Ancla f) {
					f.mover(p.x, p.y, p.z);
				} else {
					this.piezas.get(i).setPos(p);
				}
			}
		}

		public void quitar() {
			this.piezas.forEach(Entity::discard);
			this.piezas.clear();
			this.sitios.clear();
		}
	}

	private static final class Bloque extends Display.BlockDisplay {
		private final ServerPlayer de;

		Bloque(ServerLevel nivel, BlockState b, ServerPlayer de) {
			super(EntityTypes.BLOCK_DISPLAY, nivel);
			this.de = de;
			this.setBlockState(b);
		}

		void crece(Transformation hasta, int tics) {
			this.setTransformationInterpolationDuration(tics);
			this.setTransformationInterpolationDelay(0);
			this.setTransformation(hasta);
		}

		@Override
		public boolean broadcastToPlayer(ServerPlayer j) {
			return j == this.de && super.broadcastToPlayer(j);
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}

	/** Un bloque de esas medidas, centrado. */
	private static Transformation caja(float ancho, float alto, float fondo) {
		return new Transformation(new Vector3f(-ancho / 2, 0, -fondo / 2), null, new Vector3f(ancho, alto, fondo), null);
	}

	/** Una tira que va de un punto a otro, para dibujar con bloques lo que no se puede con esculturas. */
	private static Transformation tira(Vector3f a, Vector3f b, float ancho, float alto) {
		Vector3f va = new Vector3f(b).sub(a);
		Quaternionf giro = new Quaternionf().rotationTo(new Vector3f(1, 0, 0), new Vector3f(va).normalize());
		Vector3f esquina = new Vector3f(0, -alto / 2, -ancho / 2).rotate(giro).add(a);
		return new Transformation(esquina, giro, new Vector3f(va.length(), alto, ancho), null);
	}

	/** Una caja que baja en paracaídas o, si es una trampa, algo que se desploma. */
	public static final class Bulto extends Conjunto {
		private Bulto(ServerPlayer j, Vec3 pie) {
			super(j, pie);
		}
	}

	private static boolean esculpido(BlockState b) {
		return b.is(Blocks.TNT);
	}

	/** Si para verlo le hace falta, además, un bloque de los que caen: en Bedrock no existen los bloques sueltos de Java. */
	public static boolean enBloque(ServerPlayer j, BlockState b, boolean trampa) {
		return Adorno.esBedrock(j) && !(trampa && esculpido(b));
	}

	/** @param b lo que cae @param trampa sin paracaídas */
	public static Bulto bulto(ServerPlayer j, BlockState b, Vec3 pie, boolean trampa) {
		Bulto q = new Bulto(j, pie);
		if (trampa && esculpido(b) && (q.graficos || q.bedrock)) {
			if (q.bedrock) {
				q.obra("cartucho", 1, 0);
			} else {
				brilla(q.figura("cartucho", 1, 0, 1.25F), ROJO);
			}
			return q;
		}
		if (!q.bedrock) {
			brilla(q.bloque(b, 0, caja(CAJA, CAJA, CAJA)), trampa ? ROJO : ORO);
		}
		if (trampa) {
			return q;
		}
		double sube = q.bedrock ? 2.1 : CAJA + 1.6; // En Bedrock, las cuerdas entran en la caja: su altura no es exacta.
		if (q.graficos) {
			q.figura("paracaidas", sube, 0, 1.1F);
		} else if (q.bedrock) {
			q.obra("paracaidas", sube, 0);
		} else {
			q.bloque(Boceto.bloque("minecraft:yellow_wool"), 2.9, caja(3, 0.4F, 3));
			q.bloque(Boceto.bloque("minecraft:white_wool"), 3.3, caja(2, 0.35F, 2));
			for (int x = -1; x <= 1; x += 2) {
				for (int z = -1; z <= 1; z += 2) {
					q.bloque(Boceto.bloque("minecraft:oak_planks"), 0, tira(new Vector3f(x * 0.5F, CAJA, z * 0.5F), new Vector3f(x * 1.4F, 2.95F, z * 1.4F), 0.07F, 0.07F));
				}
			}
		}
		return q;
	}

	private static void brilla(Display d, int color) {
		d.setGlowColorOverride(color);
		d.setGlowingTag(true);
	}

	/** La marca del suelo. Con una sombra que crece, dice también cuándo llega lo que cae. */
	public static final class Marca extends Conjunto {
		private final float talla;
		private Bloque sombra;
		private FigurasBedrock.Ancla oscura;
		private int fase = -1;

		private Marca(ServerPlayer j, Vec3 pie, float talla) {
			super(j, pie);
			this.talla = talla;
		}

		/** Cada tic. @param queda los que faltan para que llegue @param total los que tarda */
		public void cae(int queda, int total) {
			if (this.bedrock) {
				int f = Math.min(2, 3 * (total - queda) / total);
				if (f != this.fase) {
					this.fase = f;
					if (this.oscura == null) {
						this.oscura = this.obra("sombra_" + f, SOMBRA, 0);
					} else {
						this.oscura.con("cual", FigurasBedrock.obra(PIEZA + "sombra_" + f));
					}
				}
			} else if (this.sombra == null) {
				this.sombra = this.bloque(Boceto.bloque("minecraft:black_stained_glass"), SOMBRA, caja(0.2F, 0.03F, 0.2F));
			} else if (this.fase < 0) { // El primer tamaño tiene que haber llegado antes: a partir de ahí crece solo.
				this.fase = 0;
				this.sombra.crece(caja(this.talla, 0.03F, this.talla), queda);
			}
		}
	}

	/** @param peligro un estallido rojo; si no, un cuadrado dorado de cuatro bloques de lado */
	public static Marca marca(ServerPlayer j, Vec3 pie, boolean peligro) {
		Marca m = new Marca(j, pie, peligro ? 2 : 1.8F);
		Vec3 va = j.position().subtract(pie);
		float giro = peligro ? (float) Math.toDegrees(Math.atan2(-va.x, va.z)) : 0;
		if (m.graficos) {
			brilla(m.figura(peligro ? "peligro" : "entrega", MARCA, giro, peligro ? 7 / 3F : 4 / 3F), peligro ? ROJO : ORO);
		} else if (m.bedrock) {
			m.obra(peligro ? "peligro" : "entrega", MARCA, giro);
		} else {
			BlockState b = Boceto.bloque(peligro ? "minecraft:red_concrete" : "minecraft:yellow_concrete");
			float l = peligro ? 2.1F : 1.85F;
			float[][] tiras = peligro ? new float[][] {{-l, -l, l, l}, {-l, l, l, -l}} : new float[][] {{-l, -l, l, -l}, {l, -l, l, l}, {l, l, -l, l}, {-l, l, -l, -l}};
			for (float[] t : tiras) {
				brilla(m.bloque(b, MARCA, tira(new Vector3f(t[0], 0, t[1]), new Vector3f(t[2], 0, t[3]), peligro ? 0.55F : 0.3F, 0.05F)), peligro ? ROJO : ORO);
			}
		}
		return m;
	}
}
