package com.example.gptlivecallplayground.context;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class CustomerInfoContextService {
    private final CustomerInfoContextRepository repository;
    private final CallContextRepository callContexts;

    public CustomerInfoContextService(CustomerInfoContextRepository repository, CallContextRepository callContexts) {
        this.repository = repository;
        this.callContexts = callContexts;
    }

    @Transactional(readOnly = true)
    public List<ContextRow> rows() {
        return repository.findAllByOrderByNameAsc().stream().map(c -> new ContextRow(c.getId(), c.getName(),
                c.getDescription(), SystemContextService.abbreviate(c.getTemplate()),
                usedIn(c.getId()).stream().map(Ref::name).toList())).toList();
    }

    @Transactional(readOnly = true)
    public List<ContextOption> options() {
        return repository.findAllByOrderByNameAsc().stream()
                .map(c -> new ContextOption(c.getId(), c.getName(), c.getDescription())).toList();
    }

    @Transactional(readOnly = true)
    public CustomerInfoContextForm toForm(Long id) {
        CustomerInfoContext c = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Customer info context " + id + " not found"));
        CustomerInfoContextForm form = new CustomerInfoContextForm();
        form.setId(c.getId());
        form.setName(c.getName());
        form.setDescription(c.getDescription());
        form.setTemplate(c.getTemplate());
        return form;
    }

    @Transactional
    public CustomerInfoContext save(CustomerInfoContextForm form) {
        CustomerInfoContext c = form.getId() == null ? new CustomerInfoContext()
                : repository.findById(form.getId()).orElseThrow(() -> new NoSuchElementException("Customer info context not found"));
        c.setName(form.getName().strip());
        c.setDescription(form.getDescription() == null ? "" : form.getDescription().strip());
        c.setTemplate(form.getTemplate().strip());
        return repository.save(c);
    }

    @Transactional(readOnly = true)
    public List<Ref> usedIn(Long id) {
        return callContexts.findDistinctByCustomerInfoContexts_IdOrderByNameAsc(id).stream()
                .map(c -> new Ref(c.getId(), c.getName())).toList();
    }

    @Transactional
    public void delete(Long id) {
        List<Ref> users = usedIn(id);
        if (!users.isEmpty()) {
            throw new IllegalStateException("This customer info context is used by " + users.stream().map(Ref::name).toList()
                    + ". Remove it from those call contexts first.");
        }
        repository.deleteById(id);
    }
}
