package com.xy.lucky.push.notify.channel.sms;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumbersTest {

    @Test
    void keepsPlusPrefixedNumberAndStripsSeparators() {
        assertThat(PhoneNumbers.normalize("+1 (415) 555-0100", "86")).isEqualTo("+14155550100");
    }

    @Test
    void addsDefaultCountryCodeToBareNumber() {
        assertThat(PhoneNumbers.normalize("13800138000", "86")).isEqualTo("+8613800138000");
    }

    @Test
    void doesNotDoubleCountryCodeWhenAlreadyPresent() {
        assertThat(PhoneNumbers.normalize("8613800138000", "86")).isEqualTo("+8613800138000");
    }

    @Test
    void treatsDoubleZeroAsInternationalPrefix() {
        assertThat(PhoneNumbers.normalize("008613800138000", "86")).isEqualTo("+8613800138000");
    }

    @Test
    void returnsNullForBlankOrNonNumeric() {
        assertThat(PhoneNumbers.normalize("  ", "86")).isNull();
        assertThat(PhoneNumbers.normalize(null, "86")).isNull();
        assertThat(PhoneNumbers.normalize("abc", "86")).isNull();
    }

    @Test
    void parseSplitsDomesticNumberIntoLaneFields() {
        PhoneNumbers.Normalized n = PhoneNumbers.parse("+86 138-0013-8000", "86");
        assertThat(n.e164()).isEqualTo("+8613800138000");
        assertThat(n.national()).isEqualTo("13800138000");
        assertThat(n.countryCode()).isEqualTo("86");
        assertThat(n.domestic()).isTrue();

        PhoneNumbers.Normalized bare = PhoneNumbers.parse("13800138000", "86");
        assertThat(bare.e164()).isEqualTo("+8613800138000");
        assertThat(bare.national()).isEqualTo("13800138000");
        assertThat(bare.domestic()).isTrue();
    }

    @Test
    void parseMarksForeignNumbersInternational() {
        assertThat(PhoneNumbers.parse("+14155551234", "86").domestic()).isFalse();
        PhoneNumbers.Normalized n = PhoneNumbers.parse("0014155551234", "86");
        assertThat(n.e164()).isEqualTo("+14155551234");
        assertThat(n.countryCode()).isEmpty();
        assertThat(n.domestic()).isFalse();
    }
}
