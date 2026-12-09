package org.openra2.client.audio;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.openra2.assets.AssetFormatException;
import org.openra2.assets.aud.AudFile;
import org.openra2.assets.aud.AudioBagArchive;
import org.openra2.assets.aud.AudioSample;
import org.openra2.assets.aud.WavFile;
import org.openra2.assets.retail.RetailMixLibrary;
import org.openra2.core.api.AssetId;
import org.openra2.core.api.AssetKind;
import org.openra2.mod.retail.RetailAudioCatalog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于本机零售 {@link RetailMixLibrary} 的懒加载声音资产库。
 *
 * <p>严格按「尤里扩展 {@code audiomd.idx/.bag} → 原版 {@code audio.idx/.bag} → 松散 {@code .wav} → 松散 {@code
 * .aud}」顺序查找并线程安全缓存已解码 16 位 PCM {@link AudioSample}。
 */
public final class RetailSoundBank implements SoundBank {

    private static final Logger LOGGER = LoggerFactory.getLogger(RetailSoundBank.class);

    private final RetailMixLibrary library;
    private final RetailAudioCatalog catalog;
    private final AudioBagArchive mdBag;
    private final AudioBagArchive baseBag;
    private final ConcurrentHashMap<String, Optional<AudioSample>> cache =
            new ConcurrentHashMap<>();

    private RetailSoundBank(
            RetailMixLibrary library,
            RetailAudioCatalog catalog,
            AudioBagArchive mdBag,
            AudioBagArchive baseBag) {
        this.library = library;
        this.catalog = catalog;
        this.mdBag = mdBag;
        this.baseBag = baseBag;
    }

    /**
     * 从已打开的零售 MIX 资源库打开零售音频档案（缺失的 IDX/BAG 静默跳过，损坏档案记日志后跳过）。
     *
     * @param library 已打开的零售 MIX 库，不得为 {@code null}
     * @param catalog 已解析的零售音频规则目录，不得为 {@code null}
     * @return 可用的零售声音资产库，永不为 {@code null}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static RetailSoundBank open(RetailMixLibrary library, RetailAudioCatalog catalog) {
        Objects.requireNonNull(library, "library");
        Objects.requireNonNull(catalog, "catalog");
        AudioBagArchive md = tryOpenBag(library, "audiomd.idx", "audiomd.bag");
        AudioBagArchive base = tryOpenBag(library, "audio.idx", "audio.bag");
        return new RetailSoundBank(library, catalog, md, base);
    }

    @Override
    public RetailAudioCatalog catalog() {
        return catalog;
    }

    @Override
    public Optional<AudioSample> loadSample(String sampleStem) {
        Objects.requireNonNull(sampleStem, "sampleStem");
        String normalized = normalizeStem(sampleStem);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        return cache.computeIfAbsent(normalized, this::decodeUncached);
    }

    private Optional<AudioSample> decodeUncached(String stem) {
        if (mdBag != null) {
            Optional<AudioSample> fromMd = tryDecodeBag(mdBag, stem);
            if (fromMd.isPresent()) {
                return fromMd;
            }
        }
        if (baseBag != null) {
            Optional<AudioSample> fromBase = tryDecodeBag(baseBag, stem);
            if (fromBase.isPresent()) {
                return fromBase;
            }
        }
        Optional<RetailMixLibrary.LocatedEntry> wavEntry = library.find(stem + ".wav");
        if (wavEntry.isPresent()) {
            try {
                return Optional.of(
                        WavFile.parse(
                                AssetId.of(AssetKind.AUD, stem + ".wav"), wavEntry.get().bytes()));
            } catch (AssetFormatException | IllegalArgumentException ex) {
                LOGGER.warn("解码松散 WAV 音频失败 {}: {}", stem, ex.getMessage());
            }
        }
        Optional<RetailMixLibrary.LocatedEntry> audEntry = library.find(stem + ".aud");
        if (audEntry.isPresent()) {
            try {
                return Optional.of(
                        AudFile.parse(
                                AssetId.of(AssetKind.AUD, stem + ".aud"), audEntry.get().bytes()));
            } catch (AssetFormatException | IllegalArgumentException ex) {
                LOGGER.warn("解码松散 AUD 音频失败 {}: {}", stem, ex.getMessage());
            }
        }
        return Optional.empty();
    }

    private static Optional<AudioSample> tryDecodeBag(AudioBagArchive bag, String stem) {
        try {
            return bag.decode(stem);
        } catch (AssetFormatException | IllegalArgumentException ex) {
            LOGGER.warn("从 {} 解码样本 {} 失败: {}", bag.id().name(), stem, ex.getMessage());
            return Optional.empty();
        }
    }

    private static AudioBagArchive tryOpenBag(
            RetailMixLibrary library, String idxName, String bagName) {
        Optional<RetailMixLibrary.LocatedEntry> idx = library.find(idxName);
        Optional<RetailMixLibrary.LocatedEntry> bag = library.find(bagName);
        if (idx.isEmpty() || bag.isEmpty()) {
            return null;
        }
        try {
            return AudioBagArchive.parse(
                    AssetId.of(AssetKind.AUD, idxName), idx.get().bytes(), bag.get().bytes());
        } catch (AssetFormatException | IllegalArgumentException ex) {
            LOGGER.warn("打开零售音频档案 {}/{} 失败，将跳过: {}", idxName, bagName, ex.getMessage());
            return null;
        }
    }

    private static String normalizeStem(String raw) {
        String s = raw.strip().toLowerCase(Locale.ROOT);
        if (s.startsWith("$")) {
            s = s.substring(1);
        }
        if (s.endsWith(".wav") || s.endsWith(".aud")) {
            s = s.substring(0, s.length() - 4);
        }
        return s;
    }
}
