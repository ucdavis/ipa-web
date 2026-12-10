ALTER TABLE `LineItems`
  ADD COLUMN `SectionGroupCostId` INT NULL,
  ADD UNIQUE KEY `UQ_LineItems_SectionGroupCostId` (`SectionGroupCostId`),
  ADD CONSTRAINT `FK_LineItems_SectionGroupCosts`
    FOREIGN KEY (`SectionGroupCostId`) REFERENCES `SectionGroupCosts` (`Id`)
    ON DELETE SET NULL;
