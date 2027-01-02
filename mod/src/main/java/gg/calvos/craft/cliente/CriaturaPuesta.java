package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Esqueleto;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/**
 * Una criatura que lleva puesta un jugador, como el búho o Mechita, en el hombro, o el disfraz de dinosaurio: no es una entidad, sino parte de su dibujo, y se mueve con lo que hace él (ver CapaEspalda).
 * Su figura y sus movimientos salen de herramientas/criaturas, como los de las que andan por el mundo.
 */
final class CriaturaPuesta {
	private record Clave(UUID quien, String figura) {
	}

	/** Lo que gradúan los valores de una figura, si los tiene: encogerse con quien la lleva o apartarse de su cabeza. */
	private enum Nota {
		NADA, AGACHA, APARTA
	}

	/** Los gestos que hace por su cuenta. @param cae mientras su dueño cae @param aburre cuando lleva un rato quieto */
	private record Modo(String cae, String aburre, Nota nota) {
	}

	private static final Map<String, Modo> MODOS = Map.of("buho", new Modo("aletea", "ulula", Nota.APARTA), "dinosaurio", new Modo("cae", "bosteza", Nota.AGACHA), "mechita", new Modo("patalea", "amaga", Nota.APARTA));

	/** Desde qué velocidad se nota que cae, en bloques por segundo. */
	private static final float CAE = -4;
	/** Cada cuántos segundos hace algo porque sí, si quien la lleva está quieto. */
	private static final float ABURRE = 22, ABURRE_MAS = 30;
	/** Lo que se le pide desde el servidor vale durante este tiempo, en milisegundos: si no se la está viendo, ya no se hace. */
	private static final long TARDE = 1000;
	private static final Map<Clave, CriaturaPuesta> DE = new HashMap<>();

	private final Esqueleto esqueleto;
	private final Esqueleto.Viva viva;
	private final Modo modo;
	/** Cuándo se enciende y cuándo se apaga, en segundos de su gesto, o nulo si no tiene. */
	private final float[] mecha;
	private final ItemStack[] objetos;
	private final ItemStackRenderState[] piezas;
	private final Matrix4f matriz = new Matrix4f();
	private double hora = -1;
	private float cuerpo, aburrida, acaba;
	private String haciendo, pedido;
	private long cuando;

	private CriaturaPuesta(String figura) {
		this.esqueleto = Esqueleto.de(figura);
		this.viva = this.esqueleto.new Viva();
		this.modo = MODOS.get(figura);
		this.mecha = figura.equals("mechita") ? new float[] {this.esqueleto.marca("amaga", "mecha"), this.esqueleto.marca("amaga", "pluf")} : null;
		this.objetos = new ItemStack[this.esqueleto.piezas()];
		this.piezas = new ItemStackRenderState[this.objetos.length];
		for (int i = 0; i < this.objetos.length; i++) {
			this.objetos[i] = new ItemStack(Items.PAPER);
			this.objetos[i].set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, this.esqueleto.modelo(i)));
			this.piezas[i] = new ItemStackRenderState();
		}
		this.aburrida = ABURRE;
	}

	static void registrar() {
		CalvosCraftCliente.alSalir(DE::clear);
	}

	static CriaturaPuesta de(UUID quien, String figura) {
		return DE.computeIfAbsent(new Clave(quien, figura), c -> new CriaturaPuesta(figura));
	}

	/** Que lo haga una vez, en cuanto se la vea. Falla si no sabe hacerlo: el servidor puede ser más nuevo que este modpack. */
	void pedir(String gesto) {
		this.esqueleto.gesto(gesto);
		this.pedido = gesto;
		this.cuando = Util.getMillis();
	}

	/** Las de quien ya no lleva nada, fuera. */
	static void olvidar(Set<UUID> menos) {
		DE.keySet().removeIf(c -> !menos.contains(c.quien));
	}

	/** Antes de dibujar a quien la lleva: lo que ha pasado desde el fotograma anterior. Si se dibuja varias veces en el mismo, las demás no cuentan. */
	void avanzar(LivingEntity quien, AvatarRenderState s) {
		Minecraft mc = Minecraft.getInstance();
		for (int i = 0; i < this.piezas.length; i++) {
			mc.getItemModelResolver().updateForLiving(this.piezas[i], this.objetos[i], ItemDisplayContext.NONE, quien);
		}
		double ya = quien.tickCount + mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		float dt = this.hora < 0 || ya < this.hora ? 0 : (float) Math.min(1, (ya - this.hora) / 20);
		if (this.hora < 0) {
			// Recién puesta: ya en su primer fotograma hace lo que se le ha pedido.
			this.cuerpo = s.bodyRot;
			this.sentir(quien, s, 0);
		} else if (dt > 0) {
			this.sentir(quien, s, dt);
		}
		this.hora = ya;
		this.viva.avanza(dt);
	}

	private void sentir(LivingEntity quien, AvatarRenderState s, float dt) {
		double dx = (quien.getX() - quien.xo) * 20, dz = (quien.getZ() - quien.zo) * 20, g = s.bodyRot * Mth.DEG_TO_RAD;
		float suave = 1 - (float) Math.exp(-14 * dt), vuelve = 1 - (float) Math.exp(-7 * dt);
		this.viva.frente += ((float) (-Math.sin(g) * dx + Math.cos(g) * dz) - this.viva.frente) * suave;
		this.viva.lado += ((float) (Math.cos(g) * dx + Math.sin(g) * dz) - this.viva.lado) * suave;
		float sube = quien.onGround() ? 0 : (float) (quien.getY() - quien.yo) * 20;
		this.viva.sube += (sube - this.viva.sube) * suave;
		this.viva.gira += ((dt == 0 ? 0 : Math.clamp(-Mth.wrapDegrees(s.bodyRot - this.cuerpo) / dt, -720, 720)) - this.viva.gira) * suave;
		this.cuerpo = s.bodyRot;
		// Mira hacia donde mira él.
		this.viva.miraY += (-Mth.wrapDegrees(s.yRot) - this.viva.miraY) * vuelve;
		this.viva.miraX += (-s.xRot - this.viva.miraX) * vuelve;
		if (this.modo.nota == Nota.AGACHA) {
			this.notar(0, s.isCrouching ? 1 : 0, suave);
		} else if (this.modo.nota == Nota.APARTA) {
			this.apartar(Mth.wrapDegrees(s.yRot), s.xRot, !s.headEquipment.isEmpty() || !s.headItem.isEmpty(), suave);
		}
		this.acaba -= dt;
		this.aburrida = Math.abs(this.viva.frente) + Math.abs(this.viva.lado) > 0.5F ? ABURRE : this.aburrida - dt;
		if (this.pedido != null) {
			if (Util.getMillis() - this.cuando < TARDE) {
				this.haciendo = null;
				this.hacer(this.pedido);
			}
			this.pedido = null;
			return;
		}
		boolean cae = !quien.onGround() && !quien.isInWater() && !quien.isPassenger() && sube < CAE;
		if (cae) {
			this.hacer(this.modo.cae);
		} else if (this.acaba <= 0) {
			this.hacer(null);
			if (this.aburrida <= 0) {
				this.aburrida = ABURRE + quien.getRandom().nextFloat() * ABURRE_MAS;
				this.hacer(this.modo.aburre);
			}
		}
	}

	private void notar(int valor, float nota, float suave) {
		this.viva.valores[valor] += (nota - this.viva.valores[valor]) * suave;
	}

	/**
	 * Para que no toque la cabeza de quien la lleva, que es un cubo. Sus valores son, por orden, lo que se echa hacia fuera, hacia atrás y hacia delante, de 0 a 1.
	 * La cabeza se acerca más al hombro cuanto más vuelta está, hasta 45 grados, y con algo puesto abulta más. Si se vuelve hacia la criatura mirando abajo, se le echa encima por delante; si se vuelve hacia el otro lado mirando arriba, por detrás.
	 */
	private void apartar(float vuelta, float baja, boolean lleva, float suave) {
		float g = vuelta * Mth.DEG_TO_RAD, cerca = Math.min(1, (Math.abs(Mth.cos(g)) + Math.abs(Mth.sin(g)) - 1) / 0.4142F);
		float mucho = (float) Math.pow(Math.clamp((Math.abs(vuelta) - 10) / 40, 0, 1), 1.5);
		this.notar(0, Math.max(cerca, lleva ? 0.35F : 0), suave);
		this.notar(1, vuelta < 0 ? mucho * Math.clamp(baja / 30, 0, 1) : 0, suave);
		this.notar(2, vuelta > 0 ? mucho * Math.clamp(-baja / 30, 0, 1) : 0, suave);
	}

	/** De 0 a 1, lo que blanquea mientras arde su mecha: parpadea como un creeper a punto de estallar. Solo en la figura que tenga esas marcas. */
	float destello() {
		if (this.mecha == null || !this.modo.aburre.equals(this.haciendo)) {
			return 0;
		}
		float u = (this.esqueleto.dura(this.haciendo) - this.acaba - this.mecha[0]) / (this.mecha[1] - this.mecha[0]);
		return u <= 0 || u >= 1 || (int) (u * 10) % 2 == 0 ? 0 : Math.max(0.5F, u);
	}

	private void hacer(String gesto) {
		if (gesto == null ? this.haciendo == null : gesto.equals(this.haciendo)) {
			return;
		}
		this.haciendo = gesto;
		int cual = gesto == null ? -1 : this.esqueleto.gesto(gesto);
		this.viva.toca(cual, 0, 1);
		this.acaba = gesto == null ? 0 : gesto.equals(this.modo.cae) ? 0.25F : this.esqueleto.dura(gesto);
	}

	/** Con el origen donde lo tiene su figura, hacia arriba y mirando hacia delante. */
	void dibujar(PoseStack p, SubmitNodeCollector c, int luz, int tinte, int borde) {
		for (int i = 0; i < this.piezas.length; i++) {
			p.pushPose();
			p.mulPose(this.viva.pieza(i, this.matriz).rotateY(Mth.PI));
			this.piezas[i].submit(p, c, luz, tinte, borde);
			p.popPose();
		}
	}
}
