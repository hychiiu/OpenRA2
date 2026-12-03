package org.openra2.renderer.api;

/**
 * 屏幕空间中的一个点，单位为像素，原点在视口左上，X 向右，Y 向下。
 *
 * @param x 屏幕 X 坐标
 * @param y 屏幕 Y 坐标
 */
public record ScreenPoint(float x, float y) {}
