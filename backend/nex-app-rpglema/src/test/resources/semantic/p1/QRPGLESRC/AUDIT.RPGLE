**free
ctl-opt nomain;
dcl-proc WriteAudit export;
  dcl-pi *n;
    customerId char(10) const;
    status char(10) const;
  end-pi;
  dcl-f AUDITPF disk usage(*output);
  AUDCUST = customerId;
  AUDSTAT = status;
  write AUDITREC;
end-proc;
