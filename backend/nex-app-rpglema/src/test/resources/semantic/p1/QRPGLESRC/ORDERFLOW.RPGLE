**free
/copy QRPGLESRC,ORDERTYPES
dcl-f CUSTPF disk keyed usage(*input:*update);
dcl-pr PriceOrder packed(11:2);
  quantity packed(7:0) const;
  unitPrice packed(9:2) const;
end-pr;
dcl-s customerId char(10);
dcl-s orderStatus char(10) inz('NEW');
dcl-s orderTotal packed(11:2);
dcl-s targetProgram char(10);

chain customerId CUSTPF;
if %found(CUSTPF) and STATUS = 'ACTIVE';
  orderTotal = PriceOrder(orderQuantity : unitPrice);
  if orderTotal > creditLimit;
    orderStatus = 'REVIEW';
  else;
    orderStatus = 'APPROVED';
    BALANCE = BALANCE + orderTotal;
    update CUSTREC;
  endif;
else;
  orderStatus = 'REJECTED';
endif;

callp WriteAudit(customerId : orderStatus);
call targetProgram;

*inlr = *on;
return;

dcl-proc PriceOrder;
  dcl-pi *n packed(11:2);
    quantity packed(7:0) const;
    unitPrice packed(9:2) const;
  end-pi;
  return quantity * unitPrice;
end-proc;
