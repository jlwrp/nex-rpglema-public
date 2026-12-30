**free
dcl-s statement varchar(1024);
dcl-s customerId char(10);
exec sql select STATUS, BALANCE from CUSTPF where CUSTID = :customerId;
exec sql prepare S1 from :statement;
exec sql execute immediate :statement;
