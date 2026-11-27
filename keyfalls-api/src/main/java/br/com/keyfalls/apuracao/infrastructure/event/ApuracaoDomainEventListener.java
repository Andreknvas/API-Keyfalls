package br.com.keyfalls.apuracao.infrastructure.event;

import br.com.keyfalls.apuracao.application.RecalculoPorQuestaoAnuladaHandler;
import br.com.keyfalls.concurso.domain.event.QuestaoAnulada;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Observer em memoria (@EventListener do Spring) que reage a QuestaoAnulada
 * disparando o recalculo automatico de notas e reclassificacao.
 */
@Component
public class ApuracaoDomainEventListener {

    private final RecalculoPorQuestaoAnuladaHandler handler;

    public ApuracaoDomainEventListener(RecalculoPorQuestaoAnuladaHandler handler) {
        this.handler = Objects.requireNonNull(handler);
    }

    @EventListener
    public void onQuestaoAnulada(QuestaoAnulada evento) {
        handler.tratarQuestaoAnulada(evento);
    }
}
