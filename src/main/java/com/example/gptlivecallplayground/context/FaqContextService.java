package com.example.gptlivecallplayground.context;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class FaqContextService {
    private final FaqContextRepository repository;
    private final CallContextRepository callContexts;

    public FaqContextService(FaqContextRepository repository, CallContextRepository callContexts) {
        this.repository = repository;
        this.callContexts = callContexts;
    }

    @Transactional(readOnly = true)
    public List<ContextRow> rows() {
        return repository.findAllByOrderByNameAsc().stream().map(f -> new ContextRow(f.getId(), f.getName(),
                f.getDescription(), f.getItems().size() + (f.getItems().size() == 1 ? " question" : " questions"),
                usedIn(f.getId()).stream().map(Ref::name).toList())).toList();
    }

    @Transactional(readOnly = true)
    public List<ContextOption> options() {
        return repository.findAllByOrderByNameAsc().stream()
                .map(f -> new ContextOption(f.getId(), f.getName(), f.getDescription())).toList();
    }

    @Transactional(readOnly = true)
    public FaqContextForm toForm(Long id) {
        FaqContext f = repository.findById(id).orElseThrow(() -> new NoSuchElementException("FAQ context " + id + " not found"));
        FaqContextForm form = new FaqContextForm();
        form.setId(f.getId());
        form.setName(f.getName());
        form.setDescription(f.getDescription());
        form.setIntro(f.getIntro());
        f.getItems().forEach(i -> form.getItems().add(new FaqContextForm.Faq(i.getQuestion(), i.getAnswer())));
        return form;
    }

    @Transactional
    public FaqContext save(FaqContextForm form) {
        FaqContext f = form.getId() == null ? new FaqContext()
                : repository.findById(form.getId()).orElseThrow(() -> new NoSuchElementException("FAQ context not found"));
        f.setName(form.getName().strip());
        f.setDescription(form.getDescription() == null ? "" : form.getDescription().strip());
        f.setIntro(form.getIntro() == null ? "" : form.getIntro().strip());
        f.getItems().clear();
        int position = 0;
        for (FaqContextForm.Faq faq : form.getItems()) {
            // blank rows are dropped; a half-filled row is rejected by the controller before reaching here
            if (faq.getQuestion() != null && !faq.getQuestion().isBlank() && faq.getAnswer() != null && !faq.getAnswer().isBlank()) {
                f.getItems().add(new FaqContextItem(position++, faq.getQuestion().strip(), faq.getAnswer().strip()));
            }
        }
        return repository.save(f);
    }

    @Transactional(readOnly = true)
    public List<Ref> usedIn(Long id) {
        return callContexts.findDistinctByFaqContexts_IdOrderByNameAsc(id).stream()
                .map(c -> new Ref(c.getId(), c.getName())).toList();
    }

    @Transactional
    public void delete(Long id) {
        List<Ref> users = usedIn(id);
        if (!users.isEmpty()) {
            throw new IllegalStateException("This FAQ context is used by " + users.stream().map(Ref::name).toList()
                    + ". Remove it from those call contexts first.");
        }
        repository.deleteById(id);
    }
}
