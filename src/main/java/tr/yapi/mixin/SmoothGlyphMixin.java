package tr.yapi.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.network.chat.FontDescription;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep vanilla and resource-pack fonts untouched; smooth only our own TTF glyphs. */
@Mixin(GlyphRenderState.class)
abstract class SmoothGlyphMixin {
    @Shadow public abstract TextRenderable renderable();

    @Inject(method="textureSetup",at=@At("HEAD"),cancellable=true)
    private void yapi$smoothText(CallbackInfoReturnable<TextureSetup> cir){
        var glyph=renderable();
        if(glyph instanceof TextRenderable.Styled styled
            && styled.style().getFont() instanceof FontDescription.Resource resource
            && resource.id().getNamespace().equals("yapirehberi")
            && glyph.textureView()!=null){
            cir.setReturnValue(TextureSetup.singleTextureWithLightmap(glyph.textureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)));
        }
    }
}
