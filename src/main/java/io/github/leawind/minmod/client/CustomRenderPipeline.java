package io.github.leawind.minmod.client;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.github.leawind.minmod.MinMod;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/// 自定义渲染管线示例类
///
/// 这个类展示了如何在 Minecraft 1.21+ 中创建和使用自定义渲染管线。 它主要完成以下任务：
///
/// 1. 注册一个自定义的 RenderPipeline（带或不带深度测试）
/// 2. 在游戏渲染周期的特定阶段提取和绘制几何体
/// 3. 将顶点数据上传到 GPU 缓冲区
/// 4. 执行实际的渲染绘制调用
public class CustomRenderPipeline implements ClientModInitializer {
  private static CustomRenderPipeline instance;

  private static final RenderPipeline WIREFRAME_BOX = RenderPipelines.LINES;

  private static final ByteBufferBuilder ALLOCATOR =
      new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE);

  private BufferBuilder buffer;
  private boolean isEmpty = true;

  private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
  private static final Vector3f MODEL_OFFSET = new Vector3f();
  private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

  private static final float LINE_WIDTH = 2.0F;
  private static final float NORMAL_X = 0.0F;
  private static final float NORMAL_Y = 0.0F;
  private static final float NORMAL_Z = 0.0F;

  private MappableRingBuffer vertexBuffer;

  /// 获取单例实例
  ///
  /// @return CustomRenderPipeline 的唯一实例
  public static CustomRenderPipeline getInstance() {
    return instance;
  }

  @Override
  public void onInitializeClient() {
    instance = this;
  }

  /// 主渲染回调方法
  ///
  /// @param context 世界渲染上下文，包含渲染所需的各种状态和信息
  public void extractAndDrawWaypoint(GameClientApi.RenderContext context) {
    renderWaypoint(context);
    drawWireframeBox(Minecraft.getInstance(), WIREFRAME_BOX);
  }

  /// 渲染路点/测试线框盒
  ///
  /// @param context 世界渲染上下文
  private void renderWaypoint(GameClientApi.RenderContext context) {
    isEmpty = true;

    PoseStack matrices = context.matrices;
    Vec3 camera = context.renderState.cameraRenderState.pos;

    matrices.pushPose();
    matrices.translate(-camera.x, -camera.y, -camera.z);

    if (buffer == null) {
      buffer =
          new BufferBuilder(
              ALLOCATOR, WIREFRAME_BOX.getVertexFormatMode(), WIREFRAME_BOX.getVertexFormat());
    }

    for (var aabb : GameClientApi.aabbList) {
      renderWireframeBox(
          matrices.last().pose(),
          buffer,
          (float) aabb.minX,
          (float) aabb.minY,
          (float) aabb.minZ,
          (float) aabb.maxX,
          (float) aabb.maxY,
          (float) aabb.maxZ,
          0f,
          1f,
          1f,
          1f);
      isEmpty = false;
    }

    matrices.popPose();
  }

  /// 构建线框立方体（边界框）的顶点数据
  ///
  /// @param positionMatrix 位置变换矩阵
  /// @param buffer 缓冲区构建器，用于添加顶点
  /// @param minX 立方体最小 X 坐标
  /// @param minY 立方体最小 Y 坐标
  /// @param minZ 立方体最小 Z 坐标
  /// @param maxX 立方体最大 X 坐标
  /// @param maxY 立方体最大 Y 坐标
  /// @param maxZ 立方体最大 Z 坐标
  /// @param r 红色分量 (0-1)
  /// @param g 绿色分量 (0-1)
  /// @param b 蓝色分量 (0-1)
  /// @param alpha 透明度分量 (0-1)
  private void renderWireframeBox(
      Matrix4fc positionMatrix,
      BufferBuilder buffer,
      float minX,
      float minY,
      float minZ,
      float maxX,
      float maxY,
      float maxZ,
      float r,
      float g,
      float b,
      float alpha) {
    addLine(buffer, positionMatrix, minX, minY, minZ, maxX, minY, minZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, minX, minY, maxZ, maxX, minY, maxZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, minX, minY, minZ, minX, minY, maxZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, maxX, minY, minZ, maxX, minY, maxZ, r, g, b, alpha);

    addLine(buffer, positionMatrix, minX, maxY, minZ, maxX, maxY, minZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, minX, maxY, maxZ, maxX, maxY, maxZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, minX, maxY, minZ, minX, maxY, maxZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, maxX, maxY, minZ, maxX, maxY, maxZ, r, g, b, alpha);

    addLine(buffer, positionMatrix, minX, minY, minZ, minX, maxY, minZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, maxX, minY, minZ, maxX, maxY, minZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, minX, minY, maxZ, minX, maxY, maxZ, r, g, b, alpha);
    addLine(buffer, positionMatrix, maxX, minY, maxZ, maxX, maxY, maxZ, r, g, b, alpha);
  }

  private void addLine(
      BufferBuilder buffer,
      Matrix4fc positionMatrix,
      float x1,
      float y1,
      float z1,
      float x2,
      float y2,
      float z2,
      float r,
      float g,
      float b,
      float alpha) {
    addVertex(buffer, positionMatrix, x1, y1, z1, r, g, b, alpha);
    addVertex(buffer, positionMatrix, x2, y2, z2, r, g, b, alpha);
  }

  private void addVertex(
      BufferBuilder buffer,
      Matrix4fc positionMatrix,
      float x,
      float y,
      float z,
      float r,
      float g,
      float b,
      float alpha) {
    buffer
        .addVertex(positionMatrix, x, y, z)
        .setColor(r, g, b, alpha)
        .setNormal(NORMAL_X, NORMAL_Y, NORMAL_Z)
        .setLineWidth(LINE_WIDTH);
  }

  // :::custom-pipelines:extraction-phase

  /// 将几何数据上传到 GPU 并执行绘制
  ///
  /// @param client Minecraft 客户端实例，用于获取渲染目标等信息
  /// @param pipeline 要使用的渲染管线
  private void drawWireframeBox(
      Minecraft client, @SuppressWarnings("SameParameterValue") RenderPipeline pipeline) {

    if (isEmpty) {
      return;
    }

    MeshData builtBuffer = buffer.buildOrThrow();
    MeshData.DrawState drawParameters = builtBuffer.drawState();
    VertexFormat format = drawParameters.format();

    GpuBuffer vertices = upload(drawParameters, format, builtBuffer);
    draw(client, pipeline, builtBuffer, drawParameters, vertices, format);

    vertexBuffer.rotate();
    buffer = null;
  }

  /// 将顶点数据上传到 GPU 缓冲区
  ///
  /// @param drawParameters 绘制状态参数
  /// @param format 顶点格式
  /// @param builtBuffer 已构建的网格数据
  /// @return GPU 缓冲区句柄，用于后续绘制
  private GpuBuffer upload(
      MeshData.DrawState drawParameters, VertexFormat format, MeshData builtBuffer) {
    int vertexBufferSize = drawParameters.vertexCount() * format.getVertexSize();

    if (vertexBuffer == null || vertexBuffer.size() < vertexBufferSize) {
      if (vertexBuffer != null) {
        vertexBuffer.close();
      }

      vertexBuffer =
          new MappableRingBuffer(
              () -> MinMod.MOD_ID + " example render pipeline",
              GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE,
              vertexBufferSize);
    }

    CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();

    try (GpuBuffer.MappedView mappedView =
        commandEncoder.mapBuffer(
            vertexBuffer.currentBuffer().slice(0, builtBuffer.vertexBuffer().remaining()),
            false,
            true)) {
      MemoryUtil.memCopy(builtBuffer.vertexBuffer(), mappedView.data());
    }

    return vertexBuffer.currentBuffer();
  }

  /// 执行实际的 GPU 绘制调用
  ///
  /// @param client Minecraft 客户端实例
  /// @param pipeline 渲染管线
  /// @param builtBuffer 已构建的网格数据
  /// @param drawParameters 绘制状态参数
  /// @param vertices GPU 顶点缓冲区
  /// @param format 顶点格式
  private static void draw(
      Minecraft client,
      RenderPipeline pipeline,
      MeshData builtBuffer,
      MeshData.DrawState drawParameters,
      GpuBuffer vertices,
      VertexFormat format) {
    GpuBuffer indices;
    VertexFormat.IndexType indexType;

    if (pipeline.getVertexFormatMode() == VertexFormat.Mode.QUADS) {
      builtBuffer.sortQuads(ALLOCATOR, RenderSystem.getProjectionType().vertexSorting());
      indices = pipeline.getVertexFormat().uploadImmediateIndexBuffer(builtBuffer.indexBuffer());
      indexType = builtBuffer.drawState().indexType();
    } else {
      RenderSystem.AutoStorageIndexBuffer shapeIndexBuffer =
          RenderSystem.getSequentialBuffer(pipeline.getVertexFormatMode());
      indices = shapeIndexBuffer.getBuffer(drawParameters.indexCount());
      indexType = shapeIndexBuffer.type();
    }

    GpuBufferSlice dynamicTransforms =
        RenderSystem.getDynamicUniforms()
            .writeTransform(
                RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

    try (RenderPass renderPass =
        RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(
                () -> MinMod.MOD_ID + " example render pipeline rendering",
                client.getMainRenderTarget().getColorTextureView(),
                OptionalInt.empty(),
                client.getMainRenderTarget().getDepthTextureView(),
                OptionalDouble.empty())) {
      renderPass.setPipeline(pipeline);
      RenderSystem.bindDefaultUniforms(renderPass);
      renderPass.setUniform("DynamicTransforms", dynamicTransforms);
      renderPass.setVertexBuffer(0, vertices);
      renderPass.setIndexBuffer(indices, indexType);
      renderPass.drawIndexed(0 / format.getVertexSize(), 0, drawParameters.indexCount(), 1);
    }

    builtBuffer.close();
  }

  /// 资源清理方法
  ///
  /// 当 mod 关闭或不再需要时调用，负责释放所有分配的资源
  public void close() {
    ALLOCATOR.close();

    if (vertexBuffer != null) {
      vertexBuffer.close();
      vertexBuffer = null;
    }
  }
}
