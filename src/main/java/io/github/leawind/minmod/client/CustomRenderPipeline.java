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
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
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

  // :::custom-pipelines:define-pipeline
  /// 自定义线框盒渲染管线
  ///
  /// 这个管线用于绘制一个线框立方体（边界框），直接复制自 LINES 管线
  private static final RenderPipeline WIREFRAME_BOX = RenderPipelines.LINES;

  // :::custom-pipelines:define-pipeline

  // :::custom-pipelines:extraction-phase
  /// 字节缓冲区构建器
  ///
  /// 用于分配和管理顶点数据的内存。RenderType.SMALL_BUFFER_SIZE 是典型的缓冲区大小。
  ///
  /// 这个构建器在整个渲染过程中重复使用，以提高性能。
  private static final ByteBufferBuilder allocator =
      new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE);

  /// 缓冲区构建器
  ///
  /// 这是实际用于构建几何体的构建器。它需要与特定的渲染管线关联，以获取正确的顶点格式和绘制模式。每个帧都需要重新创建或重置。
  private BufferBuilder buffer;

  // :::custom-pipelines:extraction-phase

  // :::custom-pipelines:drawing-phase
  /// 颜色调制器 - 用于在着色器中调整最终输出的颜色和透明度
  private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);

  /// 模型偏移量 - 用于在着色器中偏移模型顶点
  private static final Vector3f MODEL_OFFSET = new Vector3f();

  /// 纹理矩阵 - 用于纹理坐标变换
  private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();

  /// 可映射环形缓冲区
  ///
  /// 这是一个用于存储上传到 GPU 的顶点数据的缓冲区。环形缓冲区的设计允许我们在 GPU 处理当前缓冲区数据时，准备下一帧的数据，从而减少等待时间。
  ///
  /// 多个缓冲区轮流使用可以减少 GPU 和 CPU 之间的同步开销。
  private MappableRingBuffer vertexBuffer;

  // :::custom-pipelines:drawing-phase

  /// 获取单例实例
  ///
  /// @return CustomRenderPipeline 的唯一实例
  public static CustomRenderPipeline getInstance() {
    return instance;
  }

  /// 客户端初始化回调
  ///
  /// 当客户端 mod 初始化时调用。我们在这里：
  ///
  /// 1. 保存实例引用以便其他地方访问
  /// 2. 注册到 WorldRenderEvents.BEFORE_TRANSLUCENT 事件
  ///
  /// 这样在游戏渲染透明物体之前，我们有机会渲染我们的自定义内容
  @Override
  public void onInitializeClient() {
    instance = this;
    // 通过 fabric API 注册 BEFORE_TRANSLUCENT 事件
    WorldRenderEvents.BEFORE_TRANSLUCENT.register(this::extractAndDrawWaypoint);
  }

  /// 主渲染回调方法
  ///
  /// 这是实际被游戏调用的方法，它执行两个主要步骤：
  ///
  /// 1. 渲染路点（实际上是渲染一个测试用的填充立方体）
  /// 2. 将构建好的几何体绘制到屏幕上
  ///
  /// @param context 世界渲染上下文，包含渲染所需的各种状态和信息
  public void extractAndDrawWaypoint(WorldRenderContext context) {
    // 第一阶段：提取几何数据
    // 在这个阶段，我们构建顶点和索引数据，但还不发送到 GPU
    renderWaypoint(context);

    // 第二阶段：绘制到屏幕
    // 在这个阶段，我们将数据上传到 GPU 并执行绘制调用
    drawWireframeBox(Minecraft.getInstance(), WIREFRAME_BOX);
  }

  // :::custom-pipelines:extraction-phase
  /// 渲染路点/测试线框盒
  ///
  /// 这是几何提取阶段。我们使用 BufferBuilder 来构建线框盒的顶点数据。 这个阶段的核心思想是：
  ///
  /// 1. 保存当前的变换矩阵状态
  /// 2. 应用必要的变换（这里是移除相机位置，使线框盒在世界坐标中固定）
  /// 3. 使用 BufferBuilder 添加线框盒的顶点（包括位置和颜色）
  /// 4. 恢复矩阵状态
  ///
  /// 注意：这里构建的数据只是保存在 CPU 内存中，还没有上传到 GPU
  ///
  /// @param context 世界渲染上下文
  private void renderWaypoint(WorldRenderContext context) {
    // 获取当前的变换矩阵栈
    PoseStack matrices = context.matrices();

    // 获取相机位置，用于将线框盒放置在世界坐标中而不是屏幕坐标
    Vec3 camera = context.worldState().cameraRenderState.pos;

    // 保存当前的矩阵状态
    matrices.pushPose();

    // 反向移动相机，使线框盒固定在世界中的特定位置
    // 这样无论相机如何移动，线框盒都会显示在相对于世界的固定位置
    matrices.translate(-camera.x, -camera.y, -camera.z);

    // 如果缓冲区为空，创建一个新的 BufferBuilder
    // BufferBuilder 需要与特定的渲染管线关联，以获取正确的顶点格式
    if (buffer == null) {
      buffer =
          new BufferBuilder(
              allocator, WIREFRAME_BOX.getVertexFormatMode(), WIREFRAME_BOX.getVertexFormat());
    }

    // 渲染一个线框的立方体（边界框）
    // 参数：位置矩阵，缓冲区，起始坐标 (0, 100, 0)，结束坐标 (1, 101, 1)，颜色 (绿色，半透明)
    renderWireframeBox(matrices.last().pose(), buffer, 0f, 100f, 0f, 1f, 103f, 3f, 0f, 1f, 0f, 1f);

    // 恢复矩阵状态
    matrices.popPose();
  }

  /// 构建线框立方体（边界框）的顶点数据
  ///
  /// 这个方法手动构建一个立方体的 12 条边，每条边 2 个顶点，总共 24 个顶点。 立方体的每条边都使用 GL_LINES 的方式绘制。
  ///
  /// 顶点数据包括：
  ///
  /// - 位置：3D 坐标 (x, y, z)
  /// - 颜色：RGBA 值
  ///
  /// 边的列表：
  ///
  /// - 底部 4 条边 (z=minZ, z=maxZ, x=minX, x=maxX)
  /// - 顶部 4 条边 (z=minZ, z=maxZ, x=minX, x=maxX)
  /// - 垂直 4 条边 (连接底部和顶部的角)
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

    final float LINE_WIDTH = 2.0F;

    // Bottom edges (底部 4 条边，y = minY)
    // Edge 1: z = minZ
    buffer
        .addVertex(positionMatrix, minX, minY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, minY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 2: z = maxZ
    buffer
        .addVertex(positionMatrix, minX, minY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, minY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 3: x = minX
    buffer
        .addVertex(positionMatrix, minX, minY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, minX, minY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 4: x = maxX
    buffer
        .addVertex(positionMatrix, maxX, minY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, minY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);

    // Top edges (顶部 4 条边，y = maxY)
    // Edge 5: z = minZ
    buffer
        .addVertex(positionMatrix, minX, maxY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, maxY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 6: z = maxZ
    buffer
        .addVertex(positionMatrix, minX, maxY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, maxY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 7: x = minX
    buffer
        .addVertex(positionMatrix, minX, maxY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, minX, maxY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 8: x = maxX
    buffer
        .addVertex(positionMatrix, maxX, maxY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, maxY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);

    // Vertical edges (垂直 4 条边，连接底部和顶部)
    // Edge 9: (minX, minZ)
    buffer
        .addVertex(positionMatrix, minX, minY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, minX, maxY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 10: (maxX, minZ)
    buffer
        .addVertex(positionMatrix, maxX, minY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, maxY, minZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 11: (minX, maxZ)
    buffer
        .addVertex(positionMatrix, minX, minY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, minX, maxY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    // Edge 12: (maxX, maxZ)
    buffer
        .addVertex(positionMatrix, maxX, minY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
    buffer
        .addVertex(positionMatrix, maxX, maxY, maxZ)
        .setColor(r, g, b, alpha)
        .setNormal(0.0F, 0.0F, 0.0F)
        .setLineWidth(LINE_WIDTH);
  }

  // :::custom-pipelines:extraction-phase

  // :::custom-pipelines:drawing-phase
  /// 将几何数据上传到 GPU 并执行绘制
  ///
  /// 这是渲染的第二个主要阶段，包含以下步骤：
  ///
  /// 1. 从 BufferBuilder 构建最终的 MeshData
  /// 2. 创建或调整 GPU 顶点缓冲区的大小
  /// 3. 将顶点数据从 CPU 内存复制到 GPU 内存
  /// 4. 获取或创建索引缓冲区
  /// 5. 执行渲染通道 (RenderPass) 进行实际绘制
  ///
  /// @param client Minecraft 客户端实例，用于获取渲染目标等信息
  /// @param pipeline 要使用的渲染管线
  private void drawWireframeBox(
      Minecraft client, @SuppressWarnings("SameParameterValue") RenderPipeline pipeline) {
    // 从 BufferBuilder 构建最终的网格数据
    // 这会锁定缓冲区，准备好进行 GPU 上传
    MeshData builtBuffer = buffer.buildOrThrow();
    MeshData.DrawState drawParameters = builtBuffer.drawState();
    VertexFormat format = drawParameters.format();

    // 将数据上传到 GPU 并获取GPU缓冲区句柄
    GpuBuffer vertices = upload(drawParameters, format, builtBuffer);

    // 执行实际的绘制调用
    draw(client, pipeline, builtBuffer, drawParameters, vertices, format);

    // 环形缓冲区轮转：切换到下一个缓冲区
    // 这样可以避免 GPU 正在使用时我们还要等待
    vertexBuffer.rotate();

    // 将 buffer 置为 null，以便下一帧重新创建
    // 这是必要的，因为每个帧的几何数据都可能不同
    buffer = null;
  }

  /// 将顶点数据上传到 GPU 缓冲区
  ///
  /// 这个方法处理 CPU 到 GPU 的数据传输：
  ///
  /// 1. 计算所需的缓冲区大小（顶点数 × 顶点格式大小）
  /// 2. 如果现有缓冲区太小，则创建新的 MappableRingBuffer
  /// 3. 使用命令编码器将数据映射到 GPU 可访问的内存
  /// 4. 使用 MemoryUtil.memCopy 将顶点数据复制到 GPU 缓冲区
  ///
  /// MappableRingBuffer 的优势：
  ///
  /// - 支持 GPU 直接映射写入，减少 CPU 复制开销
  /// - 环形设计允许双缓冲或多缓冲，减少等待
  ///
  /// @param drawParameters 绘制状态参数
  /// @param format 顶点格式
  /// @param builtBuffer 已构建的网格数据
  /// @return GPU 缓冲区句柄，用于后续绘制
  private GpuBuffer upload(
      MeshData.DrawState drawParameters, VertexFormat format, MeshData builtBuffer) {
    // 计算所需的顶点缓冲区大小
    // 大小 = 顶点数量 × 每个顶点的大小（字节）
    int vertexBufferSize = drawParameters.vertexCount() * format.getVertexSize();

    // 检查现有缓冲区是否足够大，不够则重新分配
    if (vertexBuffer == null || vertexBuffer.size() < vertexBufferSize) {
      if (vertexBuffer != null) {
        // 关闭旧的缓冲区，释放资源
        vertexBuffer.close();
      }

      // 创建新的可映射环形缓冲区
      // 参数：名称、GPU 使用标志（顶点 + 可写映射）、初始大小
      vertexBuffer =
          new MappableRingBuffer(
              () -> MinMod.MOD_ID + " example render pipeline",
              GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE,
              vertexBufferSize);
    }

    // 获取命令编码器，用于与 GPU 通信
    CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();

    // 使用 GPU 直接访问方式将数据复制到缓冲区
    // mappedView.data() 返回的是 GPU 可直接写入的内存地址
    try (GpuBuffer.MappedView mappedView =
        commandEncoder.mapBuffer(
            vertexBuffer.currentBuffer().slice(0, builtBuffer.vertexBuffer().remaining()),
            false,
            true)) {
      // MemoryUtil.memCopy 是一个高效的内存复制操作
      // 将 CPU 端的顶点数据复制到 GPU 端的映射内存中
      MemoryUtil.memCopy(builtBuffer.vertexBuffer(), mappedView.data());
    }

    // 返回当前缓冲区句柄，用于后续绑定和绘制
    return vertexBuffer.currentBuffer();
  }

  /// 执行实际的 GPU 绘制调用
  ///
  /// 这是渲染管线中最关键的部分，它完成：
  ///
  /// 1. 获取或生成索引缓冲区（用于定义如何组织顶点形成图元）
  /// 2. 设置动态 Uniform 变量（变换矩阵、颜色等）
  /// 3. 创建渲染通道 RenderPass
  /// 4. 配置渲染管线状态（顶点格式、深度测试等）
  /// 5. 绑定顶点缓冲区和索引缓冲区
  /// 6. 执行索引绘制调用
  ///
  /// 关于索引绘制：
  ///
  /// - 顶点缓冲区包含所有顶点的位置、颜色等属性
  /// - 索引缓冲区定义如何将这些顶点组合成三角形（或其他图元）
  /// - 使用索引可以减少顶点数据冗余，因为多个三角形可以共享顶点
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

    // 检查渲染管线的顶点格式模式
    if (pipeline.getVertexFormatMode() == VertexFormat.Mode.QUADS) {
      // 对于 QUADS 模式（四个顶点组成一个四边形）：
      // 1. 需要对四边形进行排序，以正确处理半透明物体的遮挡关系
      // 2. 使用网格数据自带的索引缓冲区
      builtBuffer.sortQuads(allocator, RenderSystem.getProjectionType().vertexSorting());

      // 上传索引缓冲区
      indices = pipeline.getVertexFormat().uploadImmediateIndexBuffer(builtBuffer.indexBuffer());
      indexType = builtBuffer.drawState().indexType();
    } else {
      // 对于非 QUADS 模式（如 TRIANGLES）：
      // 使用渲染系统提供的顺序索引缓冲区
      // 这是预生成的索引模式，适合大多数简单几何体
      RenderSystem.AutoStorageIndexBuffer shapeIndexBuffer =
          RenderSystem.getSequentialBuffer(pipeline.getVertexFormatMode());
      indices = shapeIndexBuffer.getBuffer(drawParameters.indexCount());
      indexType = shapeIndexBuffer.type();
    }

    // 获取动态 Uniform 数据
    // 这些是传递给着色器的变量，包括模型视图矩阵、颜色调制器、纹理矩阵等
    GpuBufferSlice dynamicTransforms =
        RenderSystem.getDynamicUniforms()
            .writeTransform(
                RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

    // 创建渲染通道
    // 渲染通道是 GPU 命令的基本执行单元，定义了：
    // - 渲染目标（颜色缓冲区和深度缓冲区）
    // - 渲染管线的配置
    // - 需要绑定的资源
    try (RenderPass renderPass =
        RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(
                () -> MinMod.MOD_ID + " example render pipeline rendering",
                client.getMainRenderTarget().getColorTextureView(),
                OptionalInt.empty(),
                client.getMainRenderTarget().getDepthTextureView(),
                OptionalDouble.empty())) {
      // 设置渲染管线
      renderPass.setPipeline(pipeline);

      // 绑定默认的 Uniform 变量
      RenderSystem.bindDefaultUniforms(renderPass);

      // 设置动态变换 Uniform
      // 这个包含模型视图矩阵、颜色等信息，会传递给顶点着色器和片元着色器
      renderPass.setUniform("DynamicTransforms", dynamicTransforms);

      // 绑定顶点缓冲区到渲染通道
      // 顶点缓冲区包含所有顶点的位置、颜色、UV 等属性
      renderPass.setVertexBuffer(0, vertices);

      // 绑定索引缓冲区
      // 索引缓冲区定义了如何从顶点缓冲区中选取顶点来形成图元
      renderPass.setIndexBuffer(indices, indexType);

      // 执行索引绘制调用
      // 参数解释：
      // - 第一个 0：基础顶点索引（用于偏移顶点缓冲区中的顶点）
      // - 第二个 0：实例数量（1 表示绘制一个实例）
      // - drawParameters.indexCount()：要绘制的索引数量
      // - 最后一个 1：实例 ID 偏移
      renderPass.drawIndexed(0 / format.getVertexSize(), 0, drawParameters.indexCount(), 1);
    }

    // 关闭构建的缓冲区，释放资源
    // 这是必要的，因为 MeshData 可能持有重要的 GPU 资源
    builtBuffer.close();
  }

  // :::custom-pipelines:drawing-phase

  // :::custom-pipelines:clean-up
  /// 资源清理方法
  ///
  /// 当 mod 关闭或不再需要时调用，负责释放所有分配的资源：
  ///
  /// 1. 关闭 ByteBufferBuilder，释放 CPU 端内存
  /// 2. 关闭 MappableRingBuffer，释放 GPU 端资源
  ///
  /// 良好的资源管理可以防止内存泄漏和 GPU 资源耗尽
  ///
  /// 这个方法会在 GameRendererMixin 中调用，具体注入位置是在 GameRenderer#close() 方法返回前。
  public void close() {
    // 关闭字节缓冲区构建器
    allocator.close();

    // 关闭顶点缓冲区
    if (vertexBuffer != null) {
      vertexBuffer.close();
      vertexBuffer = null;
    }
  }
  // :::custom-pipelines:clean-up
}
