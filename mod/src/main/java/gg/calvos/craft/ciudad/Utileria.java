package gg.calvos.craft.ciudad;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Brightness;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/**
 * Las piezas esculpidas de los escenarios de /juegos (herramientas/esculpir_juegos.py): lo que se ve.
 * Lo macizo son los bloques {@code calvoscraft:obra} de debajo, que van en la estructura de cada escenario. Dónde está cada pieza lo dice juegos.json.
 */
public final class Utileria {
	/** Desde más lejos no se distinguen. */
	private static final double LEJOS = 150;
	private static final Brightness DIA = new Brightness(9, 15);

	/** Hasta dónde llega una pieza desde su centro, en bloques. */
	private static final int MEDIO = 3;

	private record Escenario(double x, int y, List<Vida.Pieza> piezas, Set<Vida.Pieza> colgadas, Set<Vida.Pieza> rotas, List<Doble> dobles) {
	}

	/** Una pieza que durante la partida cambia de modelo, como la boca de Simón. */
	private record Doble(Vida.Pieza java, Vida.Pieza bedrock, String una, String otra) {
	}

	private static final List<Escenario> TODOS = new ArrayList<>();

	private Utileria() {
	}

	/** @param datos lo de ese escenario en juegos.json @param x dónde está su centro @param y la altura en el mundo de la 0 del archivo */
	public static void preparar(ServerLevel nivel, JsonObject datos, int x, int y) {
		if (!datos.has("piezas")) {
			return;
		}
		List<Vida.Pieza> l = new ArrayList<>();
		List<Doble> dobles = new ArrayList<>();
		Set<Vida.Pieza> colgadas = new HashSet<>();
		int suelo = y + datos.get("suelo").getAsInt();
		for (JsonElement q : datos.getAsJsonArray("piezas")) {
			JsonObject o = q.getAsJsonObject();
			String modelo = "juego/" + o.get("cual").getAsString();
			float escala = o.get("escala").getAsFloat(), giro = o.get("giro").getAsFloat();
			double px = x + o.get("x").getAsDouble(), py = y + o.get("y").getAsDouble(), pz = o.get("z").getAsDouble();
			int obra = FigurasBedrock.obra(modelo);
			Supplier<Entity> java = () -> {
				Adorno.Figura f = new Adorno.Figura(nivel, modelo, Adorno::conGraficos);
				f.setTransformation(new Transformation(new Vector3f(0, 1.5F * escala, 0), null, new Vector3f(escala), null));
				f.setBrightnessOverride(DIA);
				f.setYRot(giro);
				f.setViewRange(2);
				// Con su tamaño, el cliente no la dibuja cuando queda a la espalda. Lo mide desde los pies: por eso va abajo del todo y el dibujo se sube.
				f.setWidth(3 * escala * 1.42F);
				f.setHeight(3 * escala);
				return f;
			};
			var una = new Vida.Pieza(px, py - 1.5 * escala, pz, java);
			var otra = new Vida.Pieza(px, py, pz, () -> new FigurasBedrock.Ancla(nivel, "obra").con("cual", obra).con("giro", giro));
			l.add(una);
			l.add(otra);
			if (py > suelo + 6) {
				colgadas.add(una);
				colgadas.add(otra);
			}
			if (o.has("otra")) {
				dobles.add(new Doble(una, otra, modelo, "juego/" + o.get("otra").getAsString()));
			}
		}
		TODOS.add(new Escenario(x, suelo, l, colgadas, new HashSet<>(), dobles));
	}

	public static void olvidar() {
		TODOS.clear();
	}

	/** El escenario se ha vuelto a colocar: todo está otra vez en su sitio. */
	public static void reponer(int x) {
		TODOS.stream().filter(e -> e.x == x).forEach(e -> e.rotas.clear());
	}

	/** Pone el otro modelo a las piezas que tienen dos, o el de siempre. */
	public static void cambiar(int x, boolean otro) {
		for (Escenario e : TODOS) {
			for (Doble d : e.x == x ? e.dobles : List.<Doble>of()) {
				String modelo = otro ? d.otra : d.una;
				if (d.java.viva() && d.java.entidad instanceof Adorno.Figura f) {
					f.modelo(modelo);
				}
				if (d.bedrock.viva() && d.bedrock.entidad instanceof FigurasBedrock.Ancla a) {
					a.con("cual", FigurasBedrock.obra(modelo));
				}
			}
		}
	}

	/** Destroza entera la pieza a la que pertenece ese bloque: lo que se ve y lo macizo. @return si había alguna */
	public static boolean romper(ServerLevel nivel, BlockPos donde) {
		if (!Estatua.maciza(nivel.getBlockState(donde))) {
			return false;
		}
		for (Escenario e : TODOS) {
			boolean alguna = false;
			for (Vida.Pieza p : e.piezas) {
				// Lo que cuelga de las paredes está más alto y no se toca.
				if (e.colgadas.contains(p) || Math.max(Math.abs(p.x - donde.getX() - 0.5), Math.abs(p.z - donde.getZ() - 0.5)) > MEDIO || !e.rotas.add(p)) {
					continue;
				}
				alguna = true;
				if (p.viva()) {
					p.entidad.discard();
				}
				for (BlockPos b : BlockPos.betweenClosed(Mth.floor(p.x - MEDIO), e.y, Mth.floor(p.z - MEDIO), Mth.floor(p.x + MEDIO), e.y + 9, Mth.floor(p.z + MEDIO))) {
					BlockState hay = nivel.getBlockState(b);
					if (Estatua.maciza(hay)) {
						nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Boceto.bloque("minecraft:" + Estatua.normal(hay))), b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.1);
					} else if (!hay.is(Blocks.CAMPFIRE) && !hay.is(Blocks.WATER)) {
						continue;
					}
					// El agua del pozo está a ras de suelo: que no quede un agujero.
					nivel.setBlock(b, (b.getY() == e.y ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				}
			}
			if (alguna) {
				return true;
			}
		}
		return false;
	}

	/** Pone las que falten donde haya alguien. Al irse todos, desaparecen con su zona. */
	public static void tick(ServerLevel nivel) {
		if (nivel.getServer().getTickCount() % 20 != 0 || nivel.players().isEmpty()) {
			return;
		}
		for (Escenario e : TODOS) {
			if (nivel.players().stream().noneMatch(j -> Math.abs(j.getX() - e.x) < LEJOS)) {
				continue;
			}
			for (Vida.Pieza p : e.piezas) {
				if (!p.viva() && !e.rotas.contains(p) && nivel.isPositionEntityTicking(BlockPos.containing(p.x, p.y, p.z))) {
					p.entidad = p.crear.get();
					p.entidad.setPos(p.x, p.y, p.z);
					Vida.pasajera(nivel, p.entidad);
				}
			}
		}
	}
}
