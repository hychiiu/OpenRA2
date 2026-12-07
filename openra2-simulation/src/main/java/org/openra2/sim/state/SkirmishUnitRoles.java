package org.openra2.sim.state;

import java.util.Locale;
import java.util.Objects;
import org.openra2.core.api.Command;
import org.openra2.core.api.Rules;
import org.openra2.core.api.UnitRules;

/**
 * 遭遇战规则中的单位与建筑角色识别器。
 *
 * <p>通过规则表中的 {@link UnitRules#logicalId()} 与能力属性识别矿车、矿场、基地车与防御建筑，使战术指令与采矿循环同时兼容合成规则与原版零售规则映射。
 */
public final class SkirmishUnitRoles {

    /** 禁止实例化。 */
    private SkirmishUnitRoles() {}

    /**
     * 判断该规则是否代表采矿车。
     *
     * @param unitRules 单位规则，不得为 {@code null}
     * @return 若为矿车返回 {@code true}
     * @throws NullPointerException 若 {@code unitRules} 为 {@code null}
     */
    public static boolean isHarvester(UnitRules unitRules) {
        Objects.requireNonNull(unitRules, "unitRules");
        if (unitRules.isStructure()) {
            return false;
        }
        String id = unitRules.logicalId().toLowerCase(Locale.ROOT);
        return "harvester".equals(id)
                || id.contains("harv")
                || "cmin".equals(id)
                || "horv".equals(id);
    }

    /**
     * 判断该规则是否代表矿石精炼厂。
     *
     * @param unitRules 单位规则，不得为 {@code null}
     * @return 若为矿场返回 {@code true}
     * @throws NullPointerException 若 {@code unitRules} 为 {@code null}
     */
    public static boolean isRefinery(UnitRules unitRules) {
        Objects.requireNonNull(unitRules, "unitRules");
        if (!unitRules.isStructure()) {
            return false;
        }
        String id = unitRules.logicalId().toLowerCase(Locale.ROOT);
        return id.contains("refin")
                || id.contains("proc")
                || "garefn".equals(id)
                || "narefn".equals(id)
                || "yarefn".equals(id);
    }

    /**
     * 判断该规则是否代表带有武器的防御建筑。
     *
     * @param unitRules 单位规则，不得为 {@code null}
     * @return 若为防御建筑返回 {@code true}
     * @throws NullPointerException 若 {@code unitRules} 为 {@code null}
     */
    public static boolean isDefenseStructure(UnitRules unitRules) {
        Objects.requireNonNull(unitRules, "unitRules");
        return unitRules.isStructure() && unitRules.weaponTypeId() != UnitRules.NO_WEAPON;
    }

    /**
     * 判断该规则是否代表可展开为建造场的机动基地车（MCV）。
     *
     * @param unitRules 单位规则，不得为 {@code null}
     * @return 若为基地车返回 {@code true}
     * @throws NullPointerException 若 {@code unitRules} 为 {@code null}
     */
    public static boolean isMcv(UnitRules unitRules) {
        Objects.requireNonNull(unitRules, "unitRules");
        if (unitRules.isStructure()) {
            return false;
        }
        String id = unitRules.logicalId().toLowerCase(Locale.ROOT);
        return "mcv".equals(id) || id.contains("mcv");
    }

    /**
     * 查找该单位部署展开后的建筑类型标识；不可部署时返回 {@link Command#NO_TYPE}。
     *
     * @param sourceRules 源单位规则，不得为 {@code null}
     * @param allRules 完整规则表，不得为 {@code null}
     * @return 目标建筑类型标识，或 {@link Command#NO_TYPE}
     * @throws NullPointerException 若任一参数为 {@code null}
     */
    public static int deployTargetTypeId(UnitRules sourceRules, Rules allRules) {
        Objects.requireNonNull(sourceRules, "sourceRules");
        Objects.requireNonNull(allRules, "allRules");
        if (!isMcv(sourceRules)) {
            return Command.NO_TYPE;
        }
        int[] typeIds = allRules.unitTypeIds();
        int fallback = Command.NO_TYPE;
        for (int i = 0; i < typeIds.length; i++) {
            UnitRules candidate = allRules.unit(typeIds[i]);
            if (!candidate.isStructure()) {
                continue;
            }
            String id = candidate.logicalId().toLowerCase(Locale.ROOT);
            if ("conyard".equals(id)
                    || "gacnst".equals(id)
                    || "nacnst".equals(id)
                    || "yacnst".equals(id)) {
                return candidate.typeId();
            }
            if (fallback == Command.NO_TYPE && (id.contains("cnst") || id.contains("conyard"))) {
                fallback = candidate.typeId();
            }
        }
        return fallback;
    }

    /**
     * 在规则表中查找矿车单位类型标识；若不存在则返回 {@link Command#NO_TYPE}。
     *
     * @param allRules 完整规则表，不得为 {@code null}
     * @return 矿车类型标识，或 {@link Command#NO_TYPE}
     * @throws NullPointerException 若 {@code allRules} 为 {@code null}
     */
    public static int harvesterTypeId(Rules allRules) {
        Objects.requireNonNull(allRules, "allRules");
        int[] typeIds = allRules.unitTypeIds();
        for (int i = 0; i < typeIds.length; i++) {
            UnitRules candidate = allRules.unit(typeIds[i]);
            if (isHarvester(candidate)) {
                return candidate.typeId();
            }
        }
        return Command.NO_TYPE;
    }
}
