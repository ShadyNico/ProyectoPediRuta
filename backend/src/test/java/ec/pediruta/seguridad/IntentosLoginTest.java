package ec.pediruta.seguridad;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IntentosLoginTest {

    /** Reloj que avanza solo cuando la prueba lo pide. */
    static class RelojManual extends Clock {
        private Instant ahora = Instant.parse("2026-12-29T12:00:00Z");

        void avanzar(Duration d) {
            ahora = ahora.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    private final RelojManual reloj = new RelojManual();
    private final IntentosLogin intentos = new IntentosLogin(5, Duration.ofMinutes(5), reloj);

    @Test
    void cuatroFallosTodaviaDejanIntentar() {
        for (int i = 0; i < 4; i++) {
            assertThat(intentos.fallo("ana")).isFalse();
        }
        assertThatCode(() -> intentos.verificar("ana")).doesNotThrowAnyException();
    }

    @Test
    void alQuintoFalloQuedaBloqueadoCincoMinutos() {
        for (int i = 0; i < 4; i++) {
            intentos.fallo("ana");
        }
        assertThat(intentos.fallo("ANA")).isTrue(); // mayúsculas o minúsculas: el mismo usuario

        assertThatThrownBy(() -> intentos.verificar("ana"))
                .isInstanceOf(DemasiadosIntentosException.class)
                .hasMessageContaining("5 minuto");

        reloj.avanzar(Duration.ofMinutes(5).plusSeconds(1));
        assertThatCode(() -> intentos.verificar("ana")).doesNotThrowAnyException();
        assertThat(intentos.fallos("ana")).isZero();
    }

    @Test
    void unIngresoCorrectoBorraLosFallos() {
        intentos.fallo("juan");
        intentos.fallo("juan");
        intentos.exito("juan");
        assertThat(intentos.fallos("juan")).isZero();
    }

    @Test
    void elBloqueoDeUnUsuarioNoAfectaAOtro() {
        for (int i = 0; i < 5; i++) {
            intentos.fallo("carlos");
        }
        assertThatCode(() -> intentos.verificar("luis")).doesNotThrowAnyException();
    }
}
