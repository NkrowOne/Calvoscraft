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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/**
 * Una criatura que lleva puesta un jugador, como el búho del hombro: no es una entidad, sino parte de su dibujo, y se mueve con lo que hace él (ver CapaEspalda).
 * Su figura y sus movimientos salen de herramientas/criaturas, como los de las que andan por el mundo.
 */
final class CriaturaPuesta {
	private record Clave(UUID quien, String figura) {
	}

	/** Lo que tarda en soltarse a aletear al caer, en bloques por segundo. */
	private static final float CAE = -4;
	/** Cada cuántos segundos hace algo porque sí, si quien la lleva está quieto. */
	private static final float ABURRE = 22, ABURRE_MAS = 30;
	private static final Map<Clave, CriaturaPuesta> DE = new HashMap<>();

	private final Esqueleto esqueleto;
	private final Esqueleto.Viva viva;
	private final ItemStack[] objetos;
	private final ItemStackRenderState[] piezas;
	private final Matrix4f matriz = new Matrix4f();
	private double hora = -1;
	private float cuerpo, aburrida, acaba;
	private String haciendo;

	private CriaturaPuesta(String figura) {
		this.esqueleto = Esqueleto.de(figura);
		this.viva = this.esqueleto.new Viva();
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

	static CriaturaPuesta de(LivingEntity quien, String figura) {
		return DE.computeIfAbsent(new Clave(quien.getUUID(), figura), c -> new CriaturaPuesta(figura));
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
		this.hora = ya;
		if (dt > 0) {
			this.sentir(quien, s, dt);
		}
		this.viva.avanza(dt);
	}

	private void sentir(LivingEntity quien, AvatarRenderState s, float dt) {
		double dx = (quien.getX() - quien.xo) * 20, dz = (quien.getZ() - quien.zo) * 20, g = s.bodyRot * Mth.DEG_TO_RAD;
		float suave = 1 - (float) Math.exp(-14 * dt), vuelve = 1 - (float) Math.exp(-7 * dt);
		this.viva.frente += ((float) (-Math.sin(g) * dx + Math.cos(g) * dz) - this.viva.frente) * suave;
		this.viva.lado += ((float) (Math.cos(g) * dx + Math.sin(g) * dz) - this.viva.lado) * suave;
		float sube = quien.onGround() ? 0 : (float) (quien.getY() - quien.yo) * 20;
		this.viva.sube += (sube - this.viva.sube) * suave;
		this.viva.gira += (Math.clamp(-Mth.wrapDegrees(s.bodyRot - this.cuerpo) / dt, -720, 720) - this.viva.gira) * suave;
		this.cuerpo = s.bodyRot;
		// Mira hacia donde mira él.
		this.viva.miraY += (-Mth.wrapDegrees(s.yRot) - this.viva.miraY) * vuelve;
		this.viva.miraX += (-s.xRot - this.viva.miraX) * vuelve;
		this.acaba -= dt;
		this.aburrida = Math.abs(this.viva.frente) + Math.abs(this.viva.lado) > 0.5F ? ABURRE : this.aburrida - dt;
		boolean cae = !quien.onGround() && !quien.isInWater() && !quien.isPassenger() && sube < CAE;
		if (cae) {
			this.hacer("aletea");
		} else if (this.acaba <= 0) {
			this.hacer(null);
			if (this.aburrida <= 0) {
				this.aburrida = ABURRE + quien.getRandom().nextFloat() * ABURRE_MAS;
				this.hacer("ulula");
			}
		}
	}

	private void hacer(String gesto) {
		if (gesto == null ? this.haciendo == null : gesto.equals(this.haciendo)) {
			return;
		}
		this.haciendo = gesto;
		int cual = gesto == null ? -1 : this.esqueleto.gesto(gesto);
		this.viva.toca(cual, 0, 1);
		this.acaba = gesto == null ? 0 : gesto.equals("aletea") ? 0.25F : this.esqueleto.dura(gesto);
	}

	/** Con el origen en sus pies, hacia arriba y mirando hacia delante. */
	void dibujar(PoseStack p, SubmitNodeCollector c, int luz, int tinte, int borde) {
		for (int i = 0; i < this.piezas.length; i++) {
			p.pushPose();
			p.mulPose(this.viva.pieza(i, this.matriz).rotateY(Mth.PI));
			this.piezas[i].submit(p, c, luz, tinte, borde);
			p.popPose();
		}
	}
}
