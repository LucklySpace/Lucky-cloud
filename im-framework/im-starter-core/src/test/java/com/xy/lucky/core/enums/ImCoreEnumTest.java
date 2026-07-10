package com.xy.lucky.core.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ImCoreEnumTest {

    @Test
    void enumLookupShouldBeNullSafe() {
        assertThat(IMApproveStatus.getByCode(null)).isNull();
        assertThat(IMGroupType.getByCode(null)).isNull();
        assertThat(IMStatus.getByCode(null)).isNull();
        assertThat(IMemberStatus.getByCode(null)).isNull();
        assertThat(IMessageReadStatus.getByCode(null)).isNull();
        assertThat(IMessageSendStatus.getByCode(null)).isNull();
        assertThat(IMuteScope.fromCode(null)).isNull();
        assertThat(ImGroupJoinStatus.getByCode(null)).isNull();
    }

    @Test
    void enumLookupShouldResolveKnownCodes() {
        assertThat(IMApproveStatus.fromCode(1)).contains(IMApproveStatus.APPROVED);
        assertThat(IMGroupType.fromCode(0)).contains(IMGroupType.PUBLIC);
        assertThat(IMStatus.fromCode(1)).contains(IMStatus.YES);
        assertThat(IMemberStatus.fromCode(0)).contains(IMemberStatus.GROUP_OWNER);
        assertThat(IMessageReadStatus.fromCode(1)).contains(IMessageReadStatus.ALREADY_READ);
        assertThat(IMessageSendStatus.fromCode(2)).contains(IMessageSendStatus.SENDING);
        assertThat(IMuteScope.optionalFromCode(4)).contains(IMuteScope.GROUP_ALL);
        assertThat(ImGroupJoinStatus.fromCode(2)).contains(ImGroupJoinStatus.FREE);
    }

    @Test
    void fileTypeShouldHandleCommonAndUnknownExtensions() {
        assertThat(IMFileType.fromFileName("photo.JPG")).isEqualTo(IMFileType.IMAGE);
        assertThat(IMFileType.fromExtension(" webp ")).isEqualTo(IMFileType.IMAGE);
        assertThat(IMFileType.fromFileName("archive.unknown")).isEqualTo(IMFileType.OTHER);
        assertThat(IMFileType.fromFileName(null)).isEqualTo(IMFileType.OTHER);
    }
}
