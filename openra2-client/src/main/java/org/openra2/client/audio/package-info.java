/** 音频播放。实现只根据连续两份已发布快照之间的可观察差异决定播放内容。OpenAL 调用只能出现在本包的实现里，不得泄漏到 {@code AudioEngine} 接口之外。 */
package org.openra2.client.audio;
