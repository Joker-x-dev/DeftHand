package com.joker.defthand.feature.common.api.image

/**
 * 图片预览共享元素键。
 *
 * 缩略图与查看页用同一前缀按下标生成键，导航切换时两张图才会作为同一元素过渡。
 *
 * @param prefix 同一组图片的共享元素前缀，需在同一次跳转中保持唯一
 * @param index 图片下标
 * @return 共享元素键
 * @author Joker.X
 */
fun imagePreviewSharedElementKey(prefix: String, index: Int): String = prefix + "#" + index
