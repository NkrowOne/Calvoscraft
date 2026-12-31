package gg.calvos.craft.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BufferBuilder.class)
public interface BufferBuilderAccessor {
	@Accessor("format")
	VertexFormat calvoscraft$formato();

	@Accessor("buffer")
	ByteBufferBuilder calvoscraft$memoria();

	@Accessor("vertices")
	int calvoscraft$vertices();

	@Accessor("vertices")
	void calvoscraft$vertices(int cuantos);

	@Accessor("vertexPointer")
	void calvoscraft$ultimo(long donde);

	@Accessor("elementsToFill")
	void calvoscraft$faltan(int cuales);

	@Invoker("endLastVertex")
	void calvoscraft$cerrar();
}
