/**
 * 在本机定位并打开原版尤里的复仇 MIX，只做运行时读取。
 *
 * <p>本包不会把零售资源复制进仓库。查找顺序为环境变量 {@code OPENRA2_RETAIL}、系统属性 {@code openra2.retail}、被 git 忽略的 {@code
 * openra2-local.properties}，以及默认目录 {@code /workspace/yr-retail}。
 */
package org.openra2.assets.retail;
