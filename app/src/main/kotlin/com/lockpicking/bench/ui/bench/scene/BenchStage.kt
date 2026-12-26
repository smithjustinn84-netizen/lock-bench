package com.lockpicking.bench.ui.bench.scene

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.produceState
import com.google.android.filament.MaterialInstance
import io.github.sceneview.SceneScope
import io.github.sceneview.loaders.ModelLoader
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.model.model

private const val TAG = "BenchStage"

/** Between a ghosted reflection and a ghosted lock, both blended, as the top itself is. */
private const val BENCH_PRIORITY = 3

/**
 * What the lock stands on and in front of, from `stage.glb`: the polished bench top with its brass
 * inlay, and the dark workshop behind. It belongs to no lock, so it stays put while they change.
 * [onRing] gets the inlay's material, which glows.
 */
@Composable
internal fun SceneScope.BenchStage(modelLoader: ModelLoader, path: String, onRing: (MaterialInstance) -> Unit) {
  rememberModelInstances(modelLoader, path, count = 1).firstOrNull()?.let { stage ->
    ModelNode(
      modelInstance = stage,
      autoAnimate = false,
      apply = {
        isShadowCaster = false
        for (part in renderableNodes) {
          when (part.name) {
            "Backdrop" -> part.isShadowReceiver = false
            "Bench" -> part.setPriority(BENCH_PRIORITY)
            "Inlay" -> part.materialInstances.firstOrNull()?.let(onRing)
          }
        }
      },
    )
  }
}

/**
 * Loads [count] instances of the model at [path] that share its meshes and textures. Empty until
 * they are ready, and if they cannot be loaded. The model goes when the caller does.
 */
@Composable
internal fun rememberModelInstances(modelLoader: ModelLoader, path: String, count: Int): List<ModelInstance> {
  val instances = produceState(emptyList<ModelInstance>(), modelLoader, path, count) {
    value = modelLoader.loadInstancedModel(path, count)
    if (value.isEmpty()) Log.e(TAG, "could not load $path")
  }.value
  DisposableEffect(instances) {
    onDispose { instances.firstOrNull()?.let { modelLoader.destroyModel(it.model) } }
  }
  return instances
}
