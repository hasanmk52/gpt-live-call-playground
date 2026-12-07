package com.example.gptlivecallplayground.context;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class SystemContextService {
    private final SystemContextRepository repository;
    private final CallContextRepository callContexts;

    public SystemContextService(SystemContextRepository repository, CallContextRepository callContexts) {
        this.repository = repository;
        this.callContexts = callContexts;
    }

    @Transactional(readOnly = true)
    public List<ContextRow> rows() {
        return repository.findAllByOrderByNameAsc().stream().map(s -> new ContextRow(s.getId(), s.getName(),
                s.getDescription(), abbreviate(s.getInstructions()),
                usedIn(s.getId()).stream().map(Ref::name).toList())).toList();
    }

    @Transactional(readOnly = true)
    public List<ContextOption> options() {
        return repository.findAllByOrderByNameAsc().stream()
                .map(s -> new ContextOption(s.getId(), s.getName(), s.getDescription())).toList();
    }

    @Transactional(readOnly = true)
    public SystemContextForm toForm(Long id) {
        SystemContext s = repository.findById(id).orElseThrow(() -> new NoSuchElementException("System context " + id + " not found"));
        SystemContextForm form = new SystemContextForm();
        form.setId(s.getId());
        form.setName(s.getName());
        form.setDescription(s.getDescription());
        form.setInstructions(s.getInstructions());
        return form;
    }

    @Transactional
    public SystemContext save(SystemContextForm form) {
        SystemContext s = form.getId() == null ? new SystemContext()
                : repository.findById(form.getId()).orElseThrow(() -> new NoSuchElementException("System context not found"));
        s.setName(form.getName().strip());
        s.setDescription(form.getDescription() == null ? "" : form.getDescription().strip());
        s.setInstructions(form.getInstructions().strip());
        return repository.save(s);
    }

    @Transactional(readOnly = true)
    public List<Ref> usedIn(Long id) {
        return callContexts.findDistinctBySystemContexts_IdOrderByNameAsc(id).stream()
                .map(c -> new Ref(c.getId(), c.getName())).toList();
    }

    @Transactional
    public void delete(Long id) {
        List<Ref> users = usedIn(id);
        if (!users.isEmpty()) {
            throw new IllegalStateException("This system context is used by " + users.stream().map(Ref::name).toList()
                    + ". Remove it from those call contexts first.");
        }
        repository.deleteById(id);
    }

    static String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        String flat = text.replaceAll("\\s+", " ").strip();
        return flat.length() <= 110 ? flat : flat.substring(0, 110) + "…";
    }
}
