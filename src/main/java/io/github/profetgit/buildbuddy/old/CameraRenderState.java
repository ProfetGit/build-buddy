package io.github.profetgit.buildbuddy.old;

//? if <1.21.9 {
/*import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/^* The camera of the frame being drawn, with the names the newer versions use. ^/
public final class CameraRenderState {
    public final Vec3 pos;
    public final Quaternionf orientation;
    public final Frustum cullFrustum;
    /^* Turns a position relative to the camera into the camera's own axes. ^/
    public final Matrix4f view;

    public CameraRenderState(Vec3 pos, Matrix4f view, Frustum cullFrustum) {
        this.pos = pos;
        this.view = new Matrix4f(view);
        this.orientation = view.getNormalizedRotation(new Quaternionf()).conjugate();
        this.cullFrustum = cullFrustum;
    }
}
*///?}
