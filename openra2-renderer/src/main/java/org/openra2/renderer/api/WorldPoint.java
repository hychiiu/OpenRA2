package org.openra2.renderer.api;

/**
 * 世界空间中的一个点，单位为单元格，(0, 0) 为地图原点单元格的角点。
 *
 * @param x 世界 X 坐标
 * @param y 世界 Y 坐标
 */
public record WorldPoint(float x, float y) {}
