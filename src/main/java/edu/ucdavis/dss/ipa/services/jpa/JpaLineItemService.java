package edu.ucdavis.dss.ipa.services.jpa;

import edu.ucdavis.dss.ipa.entities.BudgetScenario;
import edu.ucdavis.dss.ipa.entities.LineItem;
import edu.ucdavis.dss.ipa.entities.SectionGroupCost;
import edu.ucdavis.dss.ipa.repositories.LineItemRepository;
import edu.ucdavis.dss.ipa.services.LineItemService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class JpaLineItemService implements LineItemService {
    @Inject LineItemRepository lineItemRepository;

    @Override
    public List<LineItem> findByBudgetId(Long budgetId) {
        return lineItemRepository.findByBudgetId(budgetId);
    }

    @Override
    public LineItem findById(Long lineItemId) {
        return lineItemRepository.findById(lineItemId).orElse(null);
    }

    @Override
    @Transactional
    public void deleteById(long lineItemId) {
        lineItemRepository.deleteById(lineItemId);
    }

    @Override
    public LineItem findOrCreate(LineItem lineItemDTO) {
        LineItem lineItem = this.findById(lineItemDTO.getId());

        if (lineItem != null) {
            return lineItem;
        }

        lineItem = new LineItem();
        lineItem.setBudgetScenario(lineItemDTO.getBudgetScenario());
        lineItem.setLineItemCategory(lineItemDTO.getLineItemCategory());
        lineItem.setLineItemType(lineItemDTO.getLineItemType());
        lineItem.setTermCode(lineItemDTO.getTermCode());
        lineItem.setAmount(lineItemDTO.getAmount());
        lineItem.setDocumentNumber((lineItemDTO.getDocumentNumber()));
        lineItem.setAccountNumber((lineItemDTO.getAccountNumber()));
        lineItem.setNotes(lineItemDTO.getNotes());
        lineItem.setDescription(lineItemDTO.getDescription());
        lineItem.setTeachingAssignment(lineItemDTO.getTeachingAssignment());
        lineItem.setSectionGroupCost(lineItemDTO.getSectionGroupCost());
        lineItem.setHidden(lineItemDTO.getHidden());

        return lineItemRepository.save(lineItem);
    }

    @Override
    public LineItem update(LineItem lineItem) {
        LineItem originalLineItem = this.findById(lineItem.getId());

        if(originalLineItem == null) {
            return null;
        }

        if (originalLineItem.getBudgetScenario().getIsBudgetRequest()) {
            return null;
        }

        originalLineItem.setDescription(lineItem.getDescription());
        originalLineItem.setAmount(lineItem.getAmount());
        originalLineItem.setDocumentNumber(lineItem.getDocumentNumber());
        originalLineItem.setAccountNumber(lineItem.getAccountNumber());
        originalLineItem.setNotes(lineItem.getNotes());
        originalLineItem.setLineItemCategory(lineItem.getLineItemCategory());
        originalLineItem.setLineItemType(lineItem.getLineItemType());
        originalLineItem.setTermCode(lineItem.getTermCode());
        originalLineItem.setHidden(lineItem.getHidden());
        originalLineItem.setLocked(lineItem.getLocked());
        originalLineItem.setSectionGroupCost(lineItem.getSectionGroupCost());

        return this.lineItemRepository.save(originalLineItem);
    }

    @Override
    public LineItem createDuplicate(LineItem originalLineItem, BudgetScenario budgetScenario, Map<Long, SectionGroupCost> sectionGroupCostsByOriginalId) {
        LineItem lineItem = new LineItem();

        lineItem.setBudgetScenario(budgetScenario);

        lineItem.setNotes(originalLineItem.getNotes());
        lineItem.setAmount(originalLineItem.getAmount());
        lineItem.setDocumentNumber(originalLineItem.getDocumentNumber());
        lineItem.setAccountNumber(originalLineItem.getAccountNumber());
        lineItem.setDescription(originalLineItem.getDescription());
        lineItem.setLineItemCategory(originalLineItem.getLineItemCategory());
        lineItem.setLineItemType(originalLineItem.getLineItemType());
        lineItem.setTermCode(originalLineItem.getTermCode());
        lineItem.setHidden(originalLineItem.getHidden());
        lineItem.setTeachingAssignment(originalLineItem.getTeachingAssignment());

        if (originalLineItem.getSectionGroupCost() != null) {
            lineItem.setSectionGroupCost(sectionGroupCostsByOriginalId.get(originalLineItem.getSectionGroupCost().getId()));
        }

        return this.lineItemRepository.save(lineItem);
    }

    @Transactional
    @Override
    public List<LineItem> update(List<LineItem> lineItems) {
        List<LineItem> results = new ArrayList<>();
        for (LineItem lineItem : lineItems) {
            results.add(this.update(lineItem));
        }
        return results;
    }

    @Transactional
    @Override
    public void deleteMany(List<Long> lineItemIds) {
        for (Long lineItemId : lineItemIds) {
            this.deleteById(lineItemId);
        }
    }

    @Override
    public List<LineItem> findbyWorkgroupIdAndYear(long workgroupId, long year) {
        return lineItemRepository.findbyWorkgroupIdAndYear(workgroupId, year);
    }

    @Override
    public List<LineItem> duplicateFunds(BudgetScenario budgetScenario, BudgetScenario originalBudgetScenario, Map<Long, SectionGroupCost> sectionGroupCostsByOriginalId) {
        List<LineItem> lineItems = new ArrayList<>();

        for (LineItem originalLineItem : originalBudgetScenario.getLineItems()) {
            LineItem lineItem = this.createDuplicate(originalLineItem, budgetScenario, sectionGroupCostsByOriginalId);
            lineItems.add(lineItem);
        }

        return lineItems;
    }
}
